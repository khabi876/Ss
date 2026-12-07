package com.example.update

import java.net.URI

object UpdateVersionComparator {

    private val ALLOWED_HOSTS = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "github-releases.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    private val SAFE_REPO_SEGMENT = Regex("^[A-Za-z0-9._-]{1,100}$")
    private val VERSION_CODE_PATTERN = Regex("(?:versionCode\\s*[:=]\\s*|build[-_ ]|\\+)(\\d+)", RegexOption.IGNORE_CASE)

    fun normalizeRepoSlug(rawInput: String?): String? {
        val trimmed = rawInput?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        val cleanedPath = when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) -> {
                val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
                if (!uri.host.equals("github.com", ignoreCase = true)) return null
                uri.path.orEmpty().trim('/')
            }
            else -> trimmed.trim('/')
        }.removeSuffix(".git")

        val parts = cleanedPath.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val owner = parts[0]
        val repo = parts[1]
        if (!SAFE_REPO_SEGMENT.matches(owner) || !SAFE_REPO_SEGMENT.matches(repo)) return null
        return "$owner/$repo"
    }

    fun isAllowedGitHubDownloadUrl(rawUrl: String?): Boolean {
        val url = rawUrl?.trim().orEmpty()
        if (url.isEmpty()) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host in ALLOWED_HOSTS || host.endsWith(".githubusercontent.com")
    }

    fun extractVersionCode(tagName: String, releaseBody: String?): Int? {
        val combined = listOfNotNull(tagName, releaseBody).joinToString("\n")
        return VERSION_CODE_PATTERN.find(combined)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
    }

    fun parseSemVerParts(rawVersion: String): List<Int> {
        val withoutPrefix = rawVersion.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('+')
            .substringBefore('-')
        val nums = Regex("\\d+").findAll(withoutPrefix)
            .mapNotNull { it.value.toIntOrNull() }
            .toList()
        return if (nums.isEmpty()) listOf(0) else nums
    }

    fun isRemoteVersionNewer(
        currentVersionCode: Int,
        currentVersionName: String,
        remoteTagName: String,
        remoteBody: String?
    ): Boolean {
        val remoteCode = extractVersionCode(remoteTagName, remoteBody)
        if (remoteCode != null && remoteCode != currentVersionCode) {
            return remoteCode > currentVersionCode
        }

        val currentParts = parseSemVerParts(currentVersionName)
        val remoteParts = parseSemVerParts(remoteTagName)
        val maxLen = maxOf(currentParts.size, remoteParts.size)
        for (i in 0 until maxLen) {
            val cur = currentParts.getOrElse(i) { 0 }
            val rem = remoteParts.getOrElse(i) { 0 }
            if (rem != cur) {
                return rem > cur
            }
        }
        return false
    }
}
