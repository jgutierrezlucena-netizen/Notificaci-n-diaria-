package com.example.update

import retrofit2.http.GET
import retrofit2.http.Headers

interface GitHubUpdateApi {
    @Headers(
        "Accept: application/vnd.github+json",
        "X-GitHub-Api-Version: 2022-11-28",
        "User-Agent: PagoDiario-Android"
    )
    @GET("repos/jgutierrezlucena-netizen/Notificaci-n-diaria-/releases/latest")
    suspend fun getLatestRelease(): GitHubRelease
}
