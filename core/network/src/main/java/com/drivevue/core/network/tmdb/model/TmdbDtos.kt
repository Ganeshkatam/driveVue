package com.drivevue.core.network.tmdb.model

import com.google.gson.annotations.SerializedName

data class TmdbMovieSearchResponseDto(
    val page: Int = 1,
    val results: List<TmdbMovieSummaryDto> = emptyList(),
    @SerializedName("total_pages")
    val totalPages: Int = 1,
    @SerializedName("total_results")
    val totalResults: Int = 0
)

data class TmdbMovieSummaryDto(
    val id: Int,
    val title: String,
    @SerializedName("original_title")
    val originalTitle: String? = null,
    val overview: String? = null,
    @SerializedName("release_date")
    val releaseDate: String? = null,
    @SerializedName("poster_path")
    val posterPath: String? = null,
    @SerializedName("backdrop_path")
    val backdropPath: String? = null,
    @SerializedName("genre_ids")
    val genreIds: List<Int> = emptyList(),
    @SerializedName("vote_average")
    val voteAverage: Double? = null,
    @SerializedName("vote_count")
    val voteCount: Int? = null,
    val popularity: Double? = null,
    val adult: Boolean = false,
    @SerializedName("original_language")
    val originalLanguage: String? = null
)

data class TmdbGenreDto(
    val id: Int,
    val name: String
)

data class TmdbGenreListResponseDto(
    val genres: List<TmdbGenreDto> = emptyList()
)

data class TmdbMovieDetailsDto(
    val id: Int,
    val title: String,
    @SerializedName("original_title")
    val originalTitle: String? = null,
    val overview: String? = null,
    @SerializedName("release_date")
    val releaseDate: String? = null,
    val runtime: Int? = null,
    @SerializedName("poster_path")
    val posterPath: String? = null,
    @SerializedName("backdrop_path")
    val backdropPath: String? = null,
    val genres: List<TmdbGenreDto> = emptyList(),
    @SerializedName("vote_average")
    val voteAverage: Double? = null,
    @SerializedName("vote_count")
    val voteCount: Int? = null,
    val popularity: Double? = null,
    val tagline: String? = null,
    val status: String? = null,
    @SerializedName("imdb_id")
    val imdbId: String? = null
)
