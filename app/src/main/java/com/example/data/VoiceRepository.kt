package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class VoiceRepository(private val database: AppDatabase) {

    private val presetDao = database.presetDao()
    private val statsDao = database.usageStatsDao()
    private val pluginDao = database.voicePluginDao()

    val allPresets: Flow<List<Preset>> = presetDao.getAllPresetsFlow()
    val allStats: Flow<List<UsageStats>> = statsDao.getAllStatsFlow()
    val allPlugins: Flow<List<VoicePlugin>> = pluginDao.getAllPluginsFlow()

    suspend fun insertPreset(preset: Preset): Long {
        return presetDao.insertPreset(preset)
    }

    suspend fun deletePreset(id: Int) {
        presetDao.deletePresetById(id)
    }

    suspend fun insertStats(stats: UsageStats) {
        statsDao.insertStats(stats)
    }

    suspend fun clearAllStats() {
        statsDao.clearStats()
    }

    suspend fun updatePluginDownload(id: String, isDownloaded: Boolean) {
        pluginDao.updateDownloadStatus(id, isDownloaded)
    }

    // Prepopulate database with rich assets on first launch
    suspend fun initializeDefaultDataIfEmpty() {
        val currentPresets = allPresets.first()
        if (currentPresets.isEmpty()) {
            val defaults = listOf(
                Preset(name = "Robot Klasik", description = "Efek suara synthesizer robotik metalik", iconName = "robot", pitch = 1.0f, formant = -4.0f, echoDelay = 120, reverbDecay = 0.3f, distortion = 0.6f, isCustom = false),
                Preset(name = "Suara Helium", description = "Nada tinggi super imut menggemaskan", iconName = "helium", pitch = 1.7f, formant = 5.0f, echoDelay = 0, reverbDecay = 0.1f, distortion = 0.0f, isCustom = false),
                Preset(name = "Demon Rendah", description = "Suara monster berat, gelap, berwibawa", iconName = "demon", pitch = 0.6f, formant = -8.0f, echoDelay = 150, reverbDecay = 0.5f, distortion = 0.4f, isCustom = false),
                Preset(name = "Radio Transmisi", description = "Efek modulasi frekuensi walkie-talkie", iconName = "radio", pitch = 1.0f, formant = 1.0f, echoDelay = 80, reverbDecay = 0.1f, distortion = 0.8f, isCustom = false),
                Preset(name = "Gua Echo", description = "Reverbasi katedral luas bergaung", iconName = "reverb", pitch = 1.0f, formant = 0.0f, echoDelay = 420, reverbDecay = 0.8f, distortion = 0.1f, isCustom = false),
                Preset(name = "Karakter Anime", description = "Suara cempreng imut ala waifu Jepang", iconName = "anime", pitch = 1.5f, formant = 3.0f, echoDelay = 0, reverbDecay = 0.1f, distortion = 0.0f, isCustom = false)
            )
            for (p in defaults) {
                presetDao.insertPreset(p)
            }
        }

        val currentStats = allStats.first()
        if (currentStats.isEmpty()) {
            val mockStats = listOf(
                UsageStats(dayOfWeek = "Senin", durationSeconds = 1200, presetName = "Robot Klasik", appsOverlaid = "Discord"),
                UsageStats(dayOfWeek = "Selasa", durationSeconds = 1800, presetName = "Suara Helium", appsOverlaid = "WhatsApp"),
                UsageStats(dayOfWeek = "Rabu", durationSeconds = 900, presetName = "Demon Rendah", appsOverlaid = "Discord, Apex Legends"),
                UsageStats(dayOfWeek = "Kamis", durationSeconds = 2400, presetName = "Radio Transmisi", appsOverlaid = "WhatsApp, PUBG Mobile"),
                UsageStats(dayOfWeek = "Jumat", durationSeconds = 3100, presetName = "Gua Echo", appsOverlaid = "Discord, Valorant Mobile"),
                UsageStats(dayOfWeek = "Sabtu", durationSeconds = 1500, presetName = "Karakter Anime", appsOverlaid = "Mobile Legends"),
                UsageStats(dayOfWeek = "Minggu", durationSeconds = 2100, presetName = "Robot Klasik", appsOverlaid = "Discord")
            )
            for (s in mockStats) {
                statsDao.insertStats(s)
            }
        }

        val currentPlugins = allPlugins.first()
        if (currentPlugins.size < 10) {
            val defaultPlugins = listOf(
                VoicePlugin(id = "rvc_miku", name = "Hatsune Miku (V3 AI)", description = "AI RVC Model penyanyi Vocaloid legendaris Jepang, vokal jernih melengking.", category = "Anime & Vocaloid", fileSize = "14.2 MB", isDownloaded = false, rating = 4.9f),
                VoicePlugin(id = "rvc_goku", name = "Son Goku (DBZ Dual-Lang)", description = "Format RVC v5 dengan power saiyan penuh untuk gaming Discord live chat.", category = "Anime & Vocaloid", fileSize = "18.5 MB", isDownloaded = false, rating = 4.8f),
                VoicePlugin(id = "rvc_spongebob", name = "SpongeBob SquarePants", description = "Suara optimis, nasal-tinggi, dan riang khas Bikini Bottom.", category = "Kartun & Meme", fileSize = "12.1 MB", isDownloaded = false, rating = 4.7f),
                VoicePlugin(id = "rvc_plankton", name = "Sheldon J. Plankton", description = "Model penjahat genius bertubuh mikro dengan aksen bariton teatrikal.", category = "Kartun & Meme", fileSize = "11.4 MB", isDownloaded = false, rating = 4.9f),
                VoicePlugin(id = "rvc_squidward", name = "Squidward Tentacles", description = "Aksen sengau malas, sarkastis, dan berselera seni tinggi pencinta klarinet.", category = "Kartun & Meme", fileSize = "13.0 MB", isDownloaded = false, rating = 4.6f),
                VoicePlugin(id = "rvc_arthur", name = "Arthur Morgan (RDR2)", description = "Suara koboi RDR2 yang serak-serak basah, maskulin, berbobot berat.", category = "Karakter Game", fileSize = "22.1 MB", isDownloaded = false, rating = 4.9f),
                VoicePlugin(id = "rvc_duke", name = "Duke Nukem (Action Hero)", description = "Suara super badass, maskulin berat penuh sarkasme & distorsi aksi retro.", category = "Karakter Game", fileSize = "15.2 MB", isDownloaded = false, rating = 4.8f),
                VoicePlugin(id = "rvc_shadow", name = "Shadow the Hedgehog", description = "Format RVC gelap, dingin, misterius khas Ultimate Life-Form Sega.", category = "Karakter Game", fileSize = "16.8 MB", isDownloaded = false, rating = 4.7f),
                VoicePlugin(id = "rvc_kanye", name = "Ye (Kanye West RVC)", description = "Representasi vokal Ye era modern, ideal untuk harmonisasi lagu live.", category = "Musisi & Artis", fileSize = "24.5 MB", isDownloaded = false, rating = 4.9f),
                VoicePlugin(id = "rvc_mj", name = "Michael Jackson AI", description = "Model vokal legendaris lengkap dengan karakteristik timbre sfx ikonik.", category = "Musisi & Artis", fileSize = "20.1 MB", isDownloaded = false, rating = 4.9f),
                VoicePlugin(id = "rvc_ariana", name = "Ariana Grande", description = "Soprano manis bersuara tinggi, merdu, dengan gema kompresi studio pop.", category = "Musisi & Artis", fileSize = "19.7 MB", isDownloaded = false, rating = 4.8f),
                VoicePlugin(id = "rvc_drake", name = "Drake AI (Certified Flow)", description = "Suara monolog santai beraksen khas hip-hop masa kini.", category = "Musisi & Artis", fileSize = "21.0 MB", isDownloaded = false, rating = 4.7f),
                VoicePlugin(id = "rvc_taylor", name = "Taylor Swift (Pop Version)", description = "Model vokal jernih bersuura merdu, penuh ekspresi panggung konser.", category = "Musisi & Artis", fileSize = "20.5 MB", isDownloaded = false, rating = 4.8f),
                VoicePlugin(id = "rvc_mrbeast", name = "MrBeast (Jimmy Donaldson)", description = "Gaya bicara energetik tinggi, antusias, memotivasi, dan bersemangat.", category = "Influencer & Streamer", fileSize = "13.6 MB", isDownloaded = false, rating = 4.8f),
                VoicePlugin(id = "rvc_obama", name = "Barack Obama", description = "Aksen karismatik penuh jeda pidato kepresidenan berbobot retorika.", category = "Tokoh Publik", fileSize = "17.0 MB", isDownloaded = false, rating = 4.9f)
            )
            pluginDao.insertPlugins(defaultPlugins)
        }
    }
}
