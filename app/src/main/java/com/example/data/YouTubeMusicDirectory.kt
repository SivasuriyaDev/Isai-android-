package com.example.data

import com.example.model.YouTubeMusicDirectoryItem

object YouTubeMusicDirectory {
    val ITEMS: List<YouTubeMusicDirectoryItem> = listOf(
        // Charts
        YouTubeMusicDirectoryItem(
            id = "ytm-india-charts",
            name = "India Top 50",
            description = "Trending hits and viral chartbusters across India in every language.",
            category = "Charts",
            accentColor = 0xFFFF0033L,
            coverUrl = TamilCatalogData.COVER_TRENDING,
            searchQuery = "trending indian hits 2025",
            estimatedTracks = 40,
            language = "All",
            regionCode = "IN",
            isChart = true
        ),
        YouTubeMusicDirectoryItem(
            id = "ytm-tamil-charts",
            name = "Tamil Viral Charts",
            description = "Top trending Kollywood soundtracks & viral Tamil hits.",
            category = "Charts",
            accentColor = 0xFFFF2D55L,
            coverUrl = TamilCatalogData.COVER_KUTHU,
            searchQuery = "latest tamil hits anirudh 2025",
            estimatedTracks = 45,
            language = "Tamil",
            regionCode = "IN"
        ),
        YouTubeMusicDirectoryItem(
            id = "ytm-malayalam-charts",
            name = "Malayalam Trending",
            description = "Viral Mollywood cinema tracks & indie Malayalam hits.",
            category = "Charts",
            accentColor = 0xFF06B6D4L,
            coverUrl = TamilCatalogData.COVER_MELODY,
            searchQuery = "latest malayalam trending hits 2025",
            estimatedTracks = 45,
            language = "Malayalam"
        ),
        YouTubeMusicDirectoryItem(
            id = "ytm-telugu-charts",
            name = "Telugu Chartbusters",
            description = "Top Tollywood mass numbers, melodies & viral singles.",
            category = "Charts",
            accentColor = 0xFFF59E0BL,
            coverUrl = TamilCatalogData.COVER_TRENDING,
            searchQuery = "latest telugu trending hits 2025",
            estimatedTracks = 45,
            language = "Telugu"
        ),
        YouTubeMusicDirectoryItem(
            id = "ytm-kannada-charts",
            name = "Kannada Top Hits",
            description = "Trending Sandalwood movie albums & Bengaluru favourites.",
            category = "Charts",
            accentColor = 0xFF10B981L,
            coverUrl = TamilCatalogData.COVER_RAHMAN,
            searchQuery = "latest kannada hits 2025",
            estimatedTracks = 40,
            language = "Kannada"
        ),
        YouTubeMusicDirectoryItem(
            id = "ytm-hindi-charts",
            name = "Bollywood Top 50",
            description = "Biggest Hindi film chartbusters & trending exclusives.",
            category = "Charts",
            accentColor = 0xFFEC4899L,
            coverUrl = TamilCatalogData.COVER_MELODY,
            searchQuery = "latest bollywood hindi hits arijit 2025",
            estimatedTracks = 45,
            language = "Hindi"
        ),
        YouTubeMusicDirectoryItem(
            id = "ytm-global-charts",
            name = "Global Pop Charts",
            description = "Worldwide pop, synthwave & R&B chart toppers.",
            category = "Charts",
            accentColor = 0xFF6366F1L,
            coverUrl = TamilCatalogData.COVER_TRENDING,
            searchQuery = "global pop hits 2025",
            estimatedTracks = 40,
            language = "English",
            regionCode = "US",
            isChart = true
        ),

        // Moods & Genres
        YouTubeMusicDirectoryItem(
            id = "ytm-tamil-romance",
            name = "Tamil Late-Night Romance",
            description = "Soulful Tamil love anthems, rain melodies & soothing duets.",
            category = "Romance & Chill",
            accentColor = 0xFFFB7185L,
            coverUrl = TamilCatalogData.COVER_MELODY,
            searchQuery = "tamil romantic melody hits sid sriram",
            estimatedTracks = 45,
            language = "Tamil"
        ),
        YouTubeMusicDirectoryItem(
            id = "ytm-tamil-kuthu-gym",
            name = "Kollywood Workout & Kuthu",
            description = "High-energy mass beats, elevation BGM & dappankuthu bangers.",
            category = "Party & BGM",
            accentColor = 0xFFEF4444L,
            coverUrl = TamilCatalogData.COVER_KUTHU,
            searchQuery = "tamil kuthu mass workout hits",
            estimatedTracks = 45,
            language = "Tamil"
        ),
        YouTubeMusicDirectoryItem(
            id = "ytm-lofi-chill",
            name = "South Indian Lo-Fi & Chill",
            description = "Mellow acoustic, unplugged & serene late-night focus grooves.",
            category = "Romance & Chill",
            accentColor = 0xFF8B5CF6L,
            coverUrl = TamilCatalogData.COVER_RAHMAN,
            searchQuery = "tamil unplugged acoustic melody",
            estimatedTracks = 40,
            language = "Tamil"
        ),

        // Composers & Artists
        YouTubeMusicDirectoryItem(
            id = "ytm-anirudh-essential",
            name = "Anirudh · Top Essentials",
            description = "Every blockbuster soundtrack & viral single by Anirudh Ravichander.",
            category = "Composers & Artists",
            accentColor = 0xFFF97316L,
            coverUrl = TamilCatalogData.COVER_KUTHU,
            searchQuery = "Anirudh Ravichander hit songs",
            estimatedTracks = 50,
            language = "Tamil"
        ),
        YouTubeMusicDirectoryItem(
            id = "ytm-rahman-essential",
            name = "A.R. Rahman · Timeless Library",
            description = "Academy Award winner's iconic Tamil & Hindi masterpieces.",
            category = "Composers & Artists",
            accentColor = 0xFF22D3EEL,
            coverUrl = TamilCatalogData.COVER_RAHMAN,
            searchQuery = "A.R. Rahman evergreen tamil hits",
            estimatedTracks = 50,
            language = "Tamil"
        ),
        YouTubeMusicDirectoryItem(
            id = "ytm-yuvan-essential",
            name = "Yuvan Shankar Raja · Drug",
            description = "Signature Yuvan emotional melodies, BGM & campus anthems.",
            category = "Composers & Artists",
            accentColor = 0xFF3B82F6L,
            coverUrl = TamilCatalogData.COVER_MELODY,
            searchQuery = "Yuvan Shankar Raja hit songs",
            estimatedTracks = 45,
            language = "Tamil"
        ),
        YouTubeMusicDirectoryItem(
            id = "ytm-90s-gold",
            name = "90s Tamil Golden Cassette",
            description = "Ilaiyaraaja, Deva & classic 90s nostalgia remastered ad-free.",
            category = "Decades",
            accentColor = 0xFFD97706L,
            coverUrl = TamilCatalogData.COVER_RAHMAN,
            searchQuery = "Ilaiyaraaja 90s tamil classic hits",
            estimatedTracks = 45,
            language = "Tamil"
        ),
        YouTubeMusicDirectoryItem(
            id = "ytm-2000s-rewind",
            name = "2000s Tamil Cinema Rewind",
            description = "Harris Jayaraj, Vidyasagar & 2000s chartbusters.",
            category = "Decades",
            accentColor = 0xFFA855F7L,
            coverUrl = TamilCatalogData.COVER_MELODY,
            searchQuery = "Harris Jayaraj Vidyasagar 2000s tamil hits",
            estimatedTracks = 45,
            language = "Tamil"
        )
    )
}
