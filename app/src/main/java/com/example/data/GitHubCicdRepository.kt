package com.example.data

import com.example.model.CicdWorkflowRun
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GitHubRunsResponse(
    @Json(name = "workflow_runs") val workflowRuns: List<GitHubWorkflowRunDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowRunDto(
    val id: Long,
    val name: String? = null,
    val status: String = "unknown",
    val conclusion: String? = null,
    @Json(name = "head_branch") val headBranch: String? = null,
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "updated_at") val updatedAt: String = "",
    @Json(name = "artifacts_url") val artifactsUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubArtifactsResponse(
    val artifacts: List<GitHubArtifactDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubArtifactDto(
    val id: Long,
    val name: String,
    @Json(name = "archive_download_url") val archiveDownloadUrl: String? = null,
    val expired: Boolean = false
)

class GitHubCicdRepository {

    private val moshi: Moshi = Moshi.Builder().build()
    private val runsAdapter = moshi.adapter(GitHubRunsResponse::class.java)
    private val artifactsAdapter = moshi.adapter(GitHubArtifactsResponse::class.java)

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    suspend fun fetchWorkflowRuns(
        repoPath: String,
        token: String?
    ): Result<List<CicdWorkflowRun>> = withContext(Dispatchers.IO) {
        val cleanRepo = repoPath.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trimEnd('/')
        if (!cleanRepo.contains('/') || cleanRepo.split('/').size != 2) {
            return@withContext Result.failure(
                IllegalArgumentException("Enter a valid GitHub repo path like owner/zoya-ai-android")
            )
        }

        val url = "https://api.github.com/repos/$cleanRepo/actions/runs?per_page=5"
        val request = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/vnd.github+json")
            .apply {
                if (!token.isNullOrBlank()) {
                    addHeader("Authorization", "Bearer ${token.trim()}")
                }
            }
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val hint = when (response.code) {
                        404 -> "Repository '$cleanRepo' not found (or private — add a GitHub token)."
                        401, 403 -> "GitHub auth/rate limit error (${response.code}). Check your token or try again."
                        else -> "GitHub API error (${response.code})."
                    }
                    return@withContext Result.failure(Exception(hint))
                }

                val parsed = runsAdapter.fromJson(body)
                    ?: return@withContext Result.failure(Exception("Could not parse GitHub Actions response."))

                val mapped = parsed.workflowRuns.map { dto ->
                    val artifact = if (dto.conclusion == "success" && !dto.artifactsUrl.isNullOrBlank()) {
                        fetchFirstApkArtifact(dto.artifactsUrl, dto.htmlUrl, token)
                    } else null

                    CicdWorkflowRun(
                        id = dto.id,
                        name = dto.name ?: "Android CI Build",
                        status = dto.status,
                        conclusion = dto.conclusion,
                        branch = dto.headBranch ?: "main",
                        htmlUrl = dto.htmlUrl,
                        updatedAt = dto.updatedAt,
                        artifactDownloadUrl = artifact?.first,
                        artifactName = artifact?.second
                    )
                }
                Result.success(mapped)
            }
        } catch (_: IOException) {
            Result.failure(Exception("Network error contacting GitHub Actions. Check your connection."))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Failed to load workflow status."))
        }
    }

    private fun fetchFirstApkArtifact(
        artifactsUrl: String,
        fallbackRunUrl: String,
        token: String?
    ): Pair<String, String>? {
        return runCatching {
            val req = Request.Builder()
                .url(artifactsUrl)
                .addHeader("Accept", "application/vnd.github+json")
                .apply {
                    if (!token.isNullOrBlank()) {
                        addHeader("Authorization", "Bearer ${token.trim()}")
                    }
                }
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val parsed = artifactsAdapter.fromJson(resp.body?.string().orEmpty()) ?: return null
                val valid = parsed.artifacts.firstOrNull { !it.expired } ?: return null
                // Browser download requires GitHub run page unless authenticated; open artifact page cleanly
                val link = fallbackRunUrl.ifBlank { valid.archiveDownloadUrl.orEmpty() }
                if (link.isBlank()) null else link to valid.name
            }
        }.getOrNull()
    }
}
