package com.example.data

import com.example.model.AutoPlaylistRule
import com.example.model.ComposerSpotlight
import com.example.model.Playlist
import com.example.model.Song
import com.example.model.SpotifyDirectoryItem
import com.example.model.TamilMood
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

data class AutoPlaylistDef(
    val id: String,
    val name: String,
    val description: String,
    val coverUrl: String,
    val accentColor: Long,
    val spotifyPlaylistId: String,
    val rule: AutoPlaylistRule
)

object TamilCatalogData {

    private const val PKG = "com.aistudio.isaistream.tmklxp"
    fun resUri(name: String): String = "android.resource://$PKG/drawable/$name"

    val COVER_TRENDING get() = resUri("cover_tamil_trending")
    val COVER_KUTHU get() = resUri("cover_tamil_kuthu")
    val COVER_MELODY get() = resUri("cover_tamil_melody")
    val COVER_RAHMAN get() = resUri("cover_tamil_rahman")

    val COMPOSER_SPOTLIGHTS: List<ComposerSpotlight> = listOf(
        ComposerSpotlight(
            name = "Anirudh Ravichander",
            subtitle = "Rockstar Mass & Kuthu",
            coverUrl = "https://pickasso.spotifycdn.com/image/ab67c0de0000deef/dt/v1/img/thisisv3/4zCH9qm4R2DADamUHMCa6O/en",
            fallbackDrawableResName = "cover_tamil_kuthu",
            accentColor = 0xFF1DB954L,
            query = "Anirudh Ravichander"
        ),
        ComposerSpotlight(
            name = "A.R. Rahman",
            subtitle = "Isai Puyal Spatial Classics",
            coverUrl = "https://pickasso.spotifycdn.com/image/ab67c0de0000deef/dt/v1/img/thisisv3/1mYsTxnqsietFxj1OgoGbG/en",
            fallbackDrawableResName = "cover_tamil_rahman",
            accentColor = 0xFFD97706L,
            query = "A.R. Rahman"
        ),
        ComposerSpotlight(
            name = "Ilaiyaraaja",
            subtitle = "Isaignani Golden Maestro",
            coverUrl = "https://pickasso.spotifycdn.com/image/ab67c0de0000deef/dt/v1/img/thisisv3/3m49WVMU4zCkaVEKb8kFW7/en",
            fallbackDrawableResName = "cover_tamil_melody",
            accentColor = 0xFFEAB308L,
            query = "Ilaiyaraaja"
        ),
        ComposerSpotlight(
            name = "Yuvan Shankar Raja",
            subtitle = "U1 Soul & Youth Anthems",
            coverUrl = "https://pickasso.spotifycdn.com/image/ab67c0de0000deef/dt/v1/img/thisisv3/6AiX12wXdXFoGJ2vk8zBjy/en",
            fallbackDrawableResName = "cover_tamil_melody",
            accentColor = 0xFF8B5CF6L,
            query = "Yuvan Shankar Raja"
        ),
        ComposerSpotlight(
            name = "Harris Jayaraj",
            subtitle = "Silky Guitars & Romance",
            coverUrl = "https://pickasso.spotifycdn.com/image/ab67c0de0000deef/dt/v1/img/thisisv3/29aw5YCdIw2FEXYyAJZI8l/en",
            fallbackDrawableResName = "cover_tamil_melody",
            accentColor = 0xFF0EA5E9L,
            query = "Harris Jayaraj"
        ),
        ComposerSpotlight(
            name = "G.V. Prakash Kumar",
            subtitle = "Folk Energy & Love Hits",
            coverUrl = "https://pickasso.spotifycdn.com/image/ab67c0de0000deef/dt/v1/img/thisisv3/5VVN3xZw1i2qihfITZlvCZ/en",
            fallbackDrawableResName = "cover_tamil_trending",
            accentColor = 0xFF6366F1L,
            query = "G.V. Prakash Kumar"
        ),
        ComposerSpotlight(
            name = "Santhosh Narayanan",
            subtitle = "SaNa Brass & Indie Soul",
            coverUrl = "https://pickasso.spotifycdn.com/image/ab67c0de0000deef/dt/v1/img/thisisv3/5FVBduYaeVBb6JIghza7v6/en",
            fallbackDrawableResName = "cover_tamil_kuthu",
            accentColor = 0xFFF97316L,
            query = "Santhosh Narayanan"
        ),
        ComposerSpotlight(
            name = "Sai Abhyankkar",
            subtitle = "Viral New-Gen Pop",
            coverUrl = "https://pickasso.spotifycdn.com/image/ab67c0de0000deef/dt/v1/img/thisisv3/5jJrJU7VVmxQQLcLAmmxXc/en",
            fallbackDrawableResName = "cover_tamil_trending",
            accentColor = 0xFF22C55EL,
            query = "Sai Abhyankkar"
        )
    )

    val AUTO_PLAYLIST_DEFS: List<AutoPlaylistDef> = listOf(
        AutoPlaylistDef(
            id = "auto-anirudh-kuthu",
            name = "Anirudh Mass & Kuthu Mix",
            description = "High-energy Kollywood mass themes & theatre bangers by Anirudh.",
            coverUrl = COVER_KUTHU,
            accentColor = 0xFF1DB954L,
            spotifyPlaylistId = "37i9dQZF1DX6z20IXmBjWI",
            rule = AutoPlaylistRule(composer = "Anirudh", mood = "all", era = "all", limit = 30)
        ),
        AutoPlaylistDef(
            id = "auto-rahman-classics",
            name = "A.R. Rahman Evergreen",
            description = "Timeless soundtracks and nocturnal melodies by Isai Puyal.",
            coverUrl = COVER_RAHMAN,
            accentColor = 0xFFD97706L,
            spotifyPlaylistId = "37i9dQZF1DX0XUfTFmNBRM",
            rule = AutoPlaylistRule(composer = "Rahman", mood = "all", era = "all", limit = 30)
        ),
        AutoPlaylistDef(
            id = "auto-tamil-melodies",
            name = "Late Night Tamil Melodies",
            description = "Rainy-night acoustic ballads and soulful Tamil duets.",
            coverUrl = COVER_MELODY,
            accentColor = 0xFF0EA5E9L,
            spotifyPlaylistId = "37i9dQZF1DX35oMQf8WvWv",
            rule = AutoPlaylistRule(mood = "melody", era = "all", limit = 30)
        ),
        AutoPlaylistDef(
            id = "auto-2000s-retro",
            name = "2000s Yuvan & Harris Retro",
            description = "Cassette-era Chennai nostalgia from Yuvan and Harris Jayaraj.",
            coverUrl = "https://i.scdn.co/image/ab67706f00000002b53efcbe5f20236adf7a0018",
            accentColor = 0xFFEC4899L,
            spotifyPlaylistId = "37i9dQZF1DWTnDuST8OorZ",
            rule = AutoPlaylistRule(era = "2000s", mood = "all", limit = 28)
        ),
        AutoPlaylistDef(
            id = "auto-trending-kollywood",
            name = "Latest Kollywood Trending",
            description = "Fresh Tamil chartbusters from Hot Hits Tamil.",
            coverUrl = COVER_TRENDING,
            accentColor = 0xFF10B981L,
            spotifyPlaylistId = "37i9dQZF1DX1i3hvzHpcQV",
            rule = AutoPlaylistRule(era = "latest", mood = "all", limit = 32)
        ),
        AutoPlaylistDef(
            id = "auto-ilaiyaraaja-gold",
            name = "Isaignani Ilaiyaraaja Gold",
            description = "Evergreen 80s and 90s Tamil cinema masterworks by Raaja.",
            coverUrl = "https://pickasso.spotifycdn.com/image/ab67c0de0000deef/dt/v1/img/thisisv3/3m49WVMU4zCkaVEKb8kFW7/en",
            accentColor = 0xFFEAB308L,
            spotifyPlaylistId = "37i9dQZF1DZ06evO1WIxRk",
            rule = AutoPlaylistRule(composer = "Ilaiyaraaja", mood = "all", era = "all", limit = 25)
        ),
        AutoPlaylistDef(
            id = "auto-kollywood-kuthu-party",
            name = "Tamil Party & Kuthu Energy",
            description = "Non-stop Tamil celebration hits, dance numbers & party tracks.",
            coverUrl = "https://i.scdn.co/image/ab67706f00000002078a7ba93f9c18ee6e852ce6",
            accentColor = 0xFFF43F5EL,
            spotifyPlaylistId = "37i9dQZF1DX0nA91dV2ts4",
            rule = AutoPlaylistRule(mood = "kuthu", era = "all", limit = 28)
        )
    )

    val SPOTIFY_TAMIL_DIRECTORY: List<SpotifyDirectoryItem>
        get() = SpotifyTamilDirectory.ITEMS

    val SPOTIFY_DIRECTORY: List<SpotifyDirectoryItem> by lazy {
        SpotifyTamilDirectory.ITEMS + SpotifyRegionalDirectory.ITEMS
    }

    private fun fb(
        id: String,
        title: String,
        artist: String,
        album: String,
        composer: String,
        year: String,
        durationSec: Int,
        mood: TamilMood,
        imageUrl: String
    ) = Song(
        id = id,
        title = title,
        artist = artist,
        album = album,
        composer = composer,
        year = year,
        durationSec = durationSec,
        language = "tamil",
        mood = mood,
        imageUrl = imageUrl
    )

    val FALLBACK_TAMIL_TRACKS: List<Song> by lazy {
        listOf(
            // Latest & Trending 2024–2025
            fb("fb_veezha", "Veezha Veera", "Sai Abhyankkar, Tippu", "Hot Hits Tamil", "Sai Abhyankkar", "2025", 236, TamilMood.MASS, COVER_TRENDING),
            fb("fb_one_name", "One Name", "Anirudh Ravichander, Super Subu", "Coolie / Hot Hits Tamil", "Anirudh Ravichander", "2025", 204, TamilMood.MASS, COVER_KUTHU),
            fb("fb_katchi_sera", "Katchi Sera", "Sai Abhyankkar", "Katchi Sera", "Sai Abhyankkar", "2024", 184, TamilMood.MELODY, COVER_MELODY),
            fb("fb_aasa_kooda", "Aasa Kooda", "Sai Abhyankkar, Sai Smriti", "Aasa Kooda", "Sai Abhyankkar", "2024", 216, TamilMood.MELODY, COVER_MELODY),
            fb("fb_golden_sparrow", "Golden Sparrow", "G.V. Prakash Kumar, Sublahshini, Dhanush", "NEEK", "G.V. Prakash Kumar", "2024", 194, TamilMood.KUTHU, COVER_TRENDING),
            fb("fb_manasilaayo", "Manasilaayo", "Anirudh Ravichander, Malaysia Vasudevan", "Vettaiyan", "Anirudh Ravichander", "2024", 228, TamilMood.KUTHU, COVER_KUTHU),
            fb("fb_hunter_vantaar", "Hunter Vantaar", "Anirudh Ravichander, Siddharth Basrur", "Vettaiyan", "Anirudh Ravichander", "2024", 192, TamilMood.MASS, COVER_KUTHU),
            fb("fb_hey_minnale", "Hey Minnale", "G.V. Prakash Kumar, Haricharan, Shweta Mohan", "Amaran", "G.V. Prakash Kumar", "2024", 224, TamilMood.MELODY, COVER_MELODY),
            fb("fb_uyirey_amaran", "Uyirey", "G.V. Prakash Kumar, Nakul Abhyankar", "Amaran", "G.V. Prakash Kumar", "2024", 238, TamilMood.MELODY, COVER_MELODY),
            fb("fb_water_packet", "Water Packet", "A.R. Rahman, Santhosh Narayanan, Shweta Mohan", "Raayan", "A.R. Rahman", "2024", 215, TamilMood.KUTHU, COVER_RAHMAN),
            fb("fb_adangaatha", "Adangaatha Asuran", "A.R. Rahman, Dhanush", "Raayan", "A.R. Rahman", "2024", 240, TamilMood.MASS, COVER_RAHMAN),

            // Anirudh Ravichander
            fb("fb_hukum", "Hukum - Thalaivar Alappara", "Anirudh Ravichander, Super Subu", "Jailer", "Anirudh Ravichander", "2023", 207, TamilMood.MASS, COVER_KUTHU),
            fb("fb_kaavaalaa", "Kaavaalaa", "Anirudh Ravichander, Shilpa Rao", "Jailer", "Anirudh Ravichander", "2023", 190, TamilMood.KUTHU, COVER_KUTHU),
            fb("fb_naa_ready", "Naa Ready", "Anirudh Ravichander, Vijay, Asal Kolaar", "Leo", "Anirudh Ravichander", "2023", 248, TamilMood.KUTHU, COVER_KUTHU),
            fb("fb_badass", "Badass", "Anirudh Ravichander", "Leo", "Anirudh Ravichander", "2023", 229, TamilMood.MASS, COVER_KUTHU),
            fb("fb_arabic_kuthu", "Arabic Kuthu - Halamithi Habibo", "Anirudh Ravichander, Jonita Gandhi", "Beast", "Anirudh Ravichander", "2022", 280, TamilMood.KUTHU, COVER_KUTHU),
            fb("fb_vaathi_coming", "Vaathi Coming", "Anirudh Ravichander, Gana Balachandar", "Master", "Anirudh Ravichander", "2021", 229, TamilMood.KUTHU, COVER_KUTHU),
            fb("fb_pathala_pathala", "Pathala Pathala", "Anirudh Ravichander, Kamal Haasan", "Vikram", "Anirudh Ravichander", "2022", 211, TamilMood.KUTHU, COVER_KUTHU),
            fb("fb_vikram_title", "Vikram Title Track", "Anirudh Ravichander", "Vikram", "Anirudh Ravichander", "2022", 220, TamilMood.MASS, COVER_KUTHU),
            fb("fb_megham_karukatha", "Megham Karukatha", "Anirudh Ravichander, Dhanush", "Thiruchitrambalam", "Anirudh Ravichander", "2022", 290, TamilMood.MELODY, COVER_MELODY),
            fb("fb_thaai_kelavi", "Thaai Kelavi", "Anirudh Ravichander, Dhanush", "Thiruchitrambalam", "Anirudh Ravichander", "2022", 252, TamilMood.KUTHU, COVER_KUTHU),
            fb("fb_kanave_kanave", "Kanave Kanave", "Anirudh Ravichander", "David", "Anirudh Ravichander", "2013", 284, TamilMood.MELODY, COVER_MELODY),
            fb("fb_nee_partha", "Nee Partha Vizhigal", "Anirudh Ravichander, Vijay Yesudas, Shweta Mohan", "3", "Anirudh Ravichander", "2012", 264, TamilMood.MELODY, COVER_MELODY),

            // A.R. Rahman
            fb("fb_munbe_vaa", "Munbe Vaa", "A.R. Rahman, Shreya Ghoshal, Naresh Iyer", "Sillunu Oru Kaadhal", "A.R. Rahman", "2006", 359, TamilMood.MELODY, COVER_RAHMAN),
            fb("fb_new_york", "New York Nagaram", "A.R. Rahman", "Sillunu Oru Kaadhal", "A.R. Rahman", "2006", 378, TamilMood.MELODY, COVER_RAHMAN),
            fb("fb_hosanna", "Hosanna", "A.R. Rahman, Vijay Prakash, Suzanne D'Mello", "Vinnaithaandi Varuvaayaa", "A.R. Rahman", "2010", 329, TamilMood.MELODY, COVER_RAHMAN),
            fb("fb_anbil_avan", "Anbil Avan", "A.R. Rahman, Devan Ekambaram, Chinmayi", "Vinnaithaandi Varuvaayaa", "A.R. Rahman", "2010", 252, TamilMood.MELODY, COVER_RAHMAN),
            fb("fb_pachai_nirame", "Pachai Nirame", "A.R. Rahman, Hariharan", "Alaipayuthey", "A.R. Rahman", "2000", 356, TamilMood.MELODY, COVER_RAHMAN),
            fb("fb_snehithane", "Snehithane Snehithane", "A.R. Rahman, Sadhana Sargam, Srinivas", "Alaipayuthey", "A.R. Rahman", "2000", 292, TamilMood.MELODY, COVER_RAHMAN),
            fb("fb_uyire_uyire", "Uyire Uyire", "A.R. Rahman, Hariharan, K.S. Chithra", "Bombay", "A.R. Rahman", "1995", 432, TamilMood.MELODY, COVER_RAHMAN),
            fb("fb_kadhal_rojavae", "Kadhal Rojave", "A.R. Rahman, S.P. Balasubrahmanyam, Sujatha", "Roja", "A.R. Rahman", "1992", 303, TamilMood.MELODY, COVER_RAHMAN),
            fb("fb_petta_rap", "Pettai Rap", "A.R. Rahman, Suresh Peters, Shahul Hameed", "Kaadhalan", "A.R. Rahman", "1994", 259, TamilMood.KUTHU, COVER_RAHMAN),
            fb("fb_mustafa", "Mustafa Mustafa", "A.R. Rahman", "Kadhal Desam", "A.R. Rahman", "1996", 366, TamilMood.RETRO, COVER_RAHMAN),
            fb("fb_ennodu_nee", "Ennodu Nee Irundhaal", "A.R. Rahman, Sid Sriram, Sunitha Sarathy", "I", "A.R. Rahman", "2014", 352, TamilMood.MELODY, COVER_RAHMAN),

            // Yuvan & Harris Jayaraj
            fb("fb_oru_kal", "Oru Kal Oru Kannadi", "Yuvan Shankar Raja", "Siva Manasula Sakthi", "Yuvan Shankar Raja", "2009", 268, TamilMood.MELODY, COVER_MELODY),
            fb("fb_kadhal_valarthen", "Kadhal Valarthen", "Yuvan Shankar Raja, Kay Kay", "Manmadhan", "Yuvan Shankar Raja", "2004", 330, TamilMood.MELODY, COVER_MELODY),
            fb("fb_mankatha_theme", "Mankatha Theme Music", "Yuvan Shankar Raja", "Mankatha", "Yuvan Shankar Raja", "2011", 184, TamilMood.MASS, COVER_KUTHU),
            fb("fb_vilaiyadu_mankatha", "Vilaiyadu Mankatha", "Yuvan Shankar Raja, Ranjith, Premgi", "Mankatha", "Yuvan Shankar Raja", "2011", 362, TamilMood.KUTHU, COVER_KUTHU),
            fb("fb_pogathey", "Pogathey Pogathey", "Yuvan Shankar Raja", "Deepavali", "Yuvan Shankar Raja", "2007", 318, TamilMood.MELODY, COVER_MELODY),
            fb("fb_vaseegara", "Vaseegara", "Harris Jayaraj, Bombay Jayashri", "Minnale", "Harris Jayaraj", "2001", 298, TamilMood.MELODY, COVER_MELODY),
            fb("fb_nenjukkul_peidhidum", "Nenjukkul Peidhidum", "Harris Jayaraj, Hariharan, Krish", "Vaaranam Aayiram", "Harris Jayaraj", "2008", 368, TamilMood.MELODY, COVER_MELODY),
            fb("fb_mundhinam_parthene", "Mundhinam Parthene", "Harris Jayaraj, Naresh Iyer, Prashanthini", "Vaaranam Aayiram", "Harris Jayaraj", "2008", 336, TamilMood.MELODY, COVER_MELODY),
            fb("fb_uyirin_uyire", "Uyirin Uyire", "Harris Jayaraj, Kay Kay, Suchitra", "Kaakha Kaakha", "Harris Jayaraj", "2003", 312, TamilMood.MELODY, COVER_MELODY),
            fb("fb_unakkul_naane", "Unakkul Naane", "Harris Jayaraj, Bombay Jayashri", "Pachaikili Muthucharam", "Harris Jayaraj", "2007", 278, TamilMood.MELODY, COVER_MELODY),

            // Ilaiyaraaja Gold
            fb("fb_thendral_vandhu", "Thendral Vandhu Theendum Pothu", "Ilaiyaraaja, S. Janaki", "Avatharam", "Ilaiyaraaja", "1995", 312, TamilMood.RETRO, COVER_MELODY),
            fb("fb_sundari_kannal", "Sundari Kannal Oru Sethi", "Ilaiyaraaja, S.P. Balasubrahmanyam, S. Janaki", "Thalapathi", "Ilaiyaraaja", "1991", 428, TamilMood.RETRO, COVER_MELODY),
            fb("fb_kaattu_kuyilu", "Kaattu Kuyilu Manasukkulle", "Ilaiyaraaja, S.P. Balasubrahmanyam, K.J. Yesudas", "Thalapathi", "Ilaiyaraaja", "1991", 324, TamilMood.RETRO, COVER_KUTHU),
            fb("fb_kanmani_anbodu", "Kanmani Anbodu Kadhalan", "Ilaiyaraaja, Kamal Haasan, S. Janaki", "Guna", "Ilaiyaraaja", "1991", 330, TamilMood.RETRO, COVER_MELODY),
            fb("fb_nilave_vaa", "Nilave Vaa", "Ilaiyaraaja, S.P. Balasubrahmanyam", "Mouna Ragam", "Ilaiyaraaja", "1986", 268, TamilMood.RETRO, COVER_MELODY),
            fb("fb_poongatrile", "Ilamai Idho Idho", "Ilaiyaraaja, S.P. Balasubrahmanyam", "Sakalakala Vallavan", "Ilaiyaraaja", "1982", 274, TamilMood.KUTHU, COVER_KUTHU),

            // Santhosh Narayanan & Vidyasagar
            fb("fb_neruppu_da", "Neruppu Da", "Santhosh Narayanan, Arunraja Kamaraj", "Kabali", "Santhosh Narayanan", "2016", 216, TamilMood.MASS, COVER_KUTHU),
            fb("fb_enjoy_enjaami", "Enjoy Enjaami", "Dhee, Arivu, Santhosh Narayanan", "Enjoy Enjaami", "Santhosh Narayanan", "2021", 249, TamilMood.KUTHU, COVER_TRENDING),
            fb("fb_appadi_podu", "Appadi Podu", "Vidyasagar, KK, Anuradha Sriram", "Ghilli", "Vidyasagar", "2004", 299, TamilMood.KUTHU, COVER_KUTHU)
        )
    }

    fun buildDailyPlaylistsBundle(pool: List<Song>): List<Playlist> {
        val today = LocalDate.now()
        val dateKey = today.toString()
        val dateLabel = today.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
        val seed = dateKey.hashCode().toLong()
        val dedup = TamilMatching.deduplicateSongs(pool)

        val latest = dedup.sortedByDescending { it.year.toIntOrNull() ?: 2020 }.take(30)
        val newSongsPlaylist = Playlist(
            id = "daily-new-songs-tamil",
            name = "New Tamil Songs · $dateLabel",
            description = "Today's fresh Kollywood hits, trending reels & studio releases.",
            coverUrl = COVER_TRENDING,
            accentColor = 0xFF1DB954L,
            isAuto = true,
            isDailyMix = true,
            dailyDateKey = dateKey,
            badgeLabel = "New Today",
            sourceNote = "Updated $dateLabel",
            songs = latest.shuffled(Random(seed + 1))
        )

        val mixKuthu = dedup.filter { it.mood == TamilMood.KUTHU || it.mood == TamilMood.MASS }
            .ifEmpty { dedup }.shuffled(Random(seed + 2)).take(28)
        val mixMelody = dedup.filter { it.mood == TamilMood.MELODY || it.mood == TamilMood.ROMANTIC }
            .ifEmpty { dedup }.shuffled(Random(seed + 3)).take(28)
        val mixRetro = dedup.filter { (it.year.toIntOrNull() ?: 2024) <= 2012 || it.mood == TamilMood.RETRO }
            .ifEmpty { dedup }.shuffled(Random(seed + 4)).take(26)

        val dailyMixes = listOf(
            Playlist(
                id = "daily-auto-mix-1",
                name = "Daily Mix 1 · Fresh Kollywood",
                description = "Your daily blend of 2024–2026 Tamil blockbusters & chart leaders.",
                coverUrl = latest.firstOrNull { !TamilMatching.isGenericArtwork(it.imageUrl) }?.imageUrl ?: COVER_TRENDING,
                accentColor = 0xFF1DB954L,
                isAuto = true,
                isDailyMix = true,
                dailyDateKey = dateKey,
                badgeLabel = "Daily Mix 01",
                songs = latest.take(26)
            ),
            Playlist(
                id = "daily-auto-mix-2",
                name = "Daily Mix 2 · Mass & Kuthu",
                description = "High-voltage theatre beats from Anirudh, Sai Abhyankkar & G.V. Prakash.",
                coverUrl = COVER_KUTHU,
                accentColor = 0xFFF59E0BL,
                isAuto = true,
                isDailyMix = true,
                dailyDateKey = dateKey,
                badgeLabel = "Daily Mix 02",
                songs = mixKuthu
            ),
            Playlist(
                id = "daily-auto-mix-3",
                name = "Daily Mix 3 · Breeze & Romance",
                description = "Soulful melodies from A.R. Rahman, Harris Jayaraj & Yuvan Shankar Raja.",
                coverUrl = COVER_MELODY,
                accentColor = 0xFFEC4899L,
                isAuto = true,
                isDailyMix = true,
                dailyDateKey = dateKey,
                badgeLabel = "Daily Mix 03",
                songs = mixMelody
            ),
            Playlist(
                id = "daily-auto-mix-4",
                name = "Daily Mix 4 · Golden Era Rewind",
                description = "Ilaiyaraaja, 90s Rahman & 2000s cassette classics.",
                coverUrl = COVER_RAHMAN,
                accentColor = 0xFFEAB308L,
                isAuto = true,
                isDailyMix = true,
                dailyDateKey = dateKey,
                badgeLabel = "Daily Mix 04",
                songs = mixRetro
            )
        )

        val classicAuto = AUTO_PLAYLIST_DEFS.map { def ->
            TamilMatching.buildAutoPlaylist(
                id = def.id,
                name = def.name,
                description = def.description,
                coverUrl = def.coverUrl,
                accentColor = def.accentColor,
                rule = def.rule,
                pool = dedup
            ).copy(
                spotifyPlaylistId = def.spotifyPlaylistId,
                spotifyUrl = "https://open.spotify.com/playlist/${def.spotifyPlaylistId}"
            )
        }

        return listOf(newSongsPlaylist) + dailyMixes + classicAuto
    }
}
