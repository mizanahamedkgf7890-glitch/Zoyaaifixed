package com.example.actions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.model.ContactCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed class ContactSearchResult {
    data object PermissionRequired : ContactSearchResult()
    data object NotFound : ContactSearchResult()
    data class SingleMatch(val contact: ContactCandidate) : ContactSearchResult()
    data class MultipleMatches(val contacts: List<ContactCandidate>) : ContactSearchResult()
}

class ContactRepository(private val context: Context) {

    fun hasContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun findMatchingContacts(query: String): ContactSearchResult = withContext(Dispatchers.IO) {
        if (!hasContactsPermission()) {
            return@withContext ContactSearchResult.PermissionRequired
        }

        val cleanQuery = query.trim().lowercase().replace(Regex("\\s+"), " ")
        if (cleanQuery.isEmpty()) return@withContext ContactSearchResult.NotFound

        val queryTokens = cleanQuery.split(" ").filter { it.isNotBlank() }
        val scoredMatches = mutableListOf<Pair<Int, ContactCandidate>>()
        val seenKeys = mutableSetOf<String>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        )

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)

                while (cursor.moveToNext()) {
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val rawNumber = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    if (displayName.isEmpty() || rawNumber.isEmpty()) continue

                    val normalizedDigits = normalizePhoneDigits(rawNumber)
                    if (normalizedDigits.length < 3) continue

                    val score = scoreMatch(displayName.lowercase(), cleanQuery, queryTokens)
                    if (score <= 0) continue

                    val dedupeKey = "${displayName.lowercase()}|$normalizedDigits"
                    if (!seenKeys.add(dedupeKey)) continue

                    val typeInt = if (typeIdx >= 0) cursor.getInt(typeIdx) else ContactsContract.CommonDataKinds.Phone.TYPE_OTHER
                    val customLabel = if (labelIdx >= 0) cursor.getString(labelIdx) else null
                    val typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                        context.resources,
                        typeInt,
                        customLabel
                    ).toString()

                    scoredMatches.add(
                        score to ContactCandidate(
                            name = displayName,
                            phoneNumber = rawNumber,
                            typeLabel = typeLabel
                        )
                    )
                }
            }
        }

        if (scoredMatches.isEmpty()) {
            return@withContext ContactSearchResult.NotFound
        }

        val sorted = scoredMatches
            .sortedWith(compareByDescending<Pair<Int, ContactCandidate>> { it.first }.thenBy { it.second.name })

        val topScore = sorted.first().first
        // If there is an exact name match (score >= 100) and only one contact has that exact match, prefer it
        val exactMatches = sorted.filter { it.first >= 100 }.map { it.second }
        if (exactMatches.size == 1) {
            return@withContext ContactSearchResult.SingleMatch(exactMatches.first())
        }
        if (exactMatches.size > 1) {
            return@withContext ContactSearchResult.MultipleMatches(exactMatches.take(5))
        }

        // Otherwise keep strong matches close to topScore
        val strongMatches = sorted
            .filter { it.first >= (topScore - 20).coerceAtLeast(30) }
            .map { it.second }
            .take(5)

        return@withContext when {
            strongMatches.isEmpty() -> ContactSearchResult.NotFound
            strongMatches.size == 1 -> ContactSearchResult.SingleMatch(strongMatches.first())
            else -> ContactSearchResult.MultipleMatches(strongMatches)
        }
    }

    private fun scoreMatch(nameLower: String, cleanQuery: String, queryTokens: List<String>): Int {
        if (nameLower == cleanQuery) return 120
        if (nameLower.startsWith("$cleanQuery ") || nameLower.startsWith(cleanQuery)) return 90
        if (nameLower.contains(cleanQuery)) return 75
        val nameTokens = nameLower.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (queryTokens.isNotEmpty() && queryTokens.all { qt -> nameTokens.any { nt -> nt.startsWith(qt) || nt.contains(qt) } }) {
            return 65
        }
        // Check if query tokens match at least first word (e.g. user said "Nehal Bhai" and contact is "Nehal")
        val primaryToken = queryTokens.firstOrNull().orEmpty()
        if (primaryToken.length >= 3 && nameTokens.any { it == primaryToken || it.startsWith(primaryToken) }) {
            return 45
        }
        return 0
    }

    private fun normalizePhoneDigits(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }
}
