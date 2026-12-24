package com.shinmanager.app.feature.files.domain

/** Kategori ikon di daftar file. Berdasarkan ekstensi saja; tidak memengaruhi cara file dibuka. */
enum class IconCategory {
    FOLDER, IMAGE, VIDEO, AUDIO, ARCHIVE, APK, PDF, DOCUMENT, CODE, OTHER;

    companion object {
        private val byExtension: Map<String, IconCategory> = buildMap {
            fun add(category: IconCategory, list: String) = list.split(' ').forEach { put(it, category) }
            add(IMAGE, "png jpg jpeg gif webp bmp heic heif")
            add(VIDEO, "mp4 mkv webm mov avi 3gp m4v ts flv")
            add(AUDIO, "mp3 m4a aac wav flac ogg opus amr mid")
            add(ARCHIVE, "zip jar 7z rar tar gz bz2 xz zst")
            add(APK, "apk apks xapk apkm aab")
            add(PDF, "pdf")
            add(DOCUMENT, "txt md log rtf doc docx xls xlsx ppt pptx odt ods odp csv epub")
            add(CODE, "kt kts java py js html htm css json xml yml yaml toml sh c h cpp rs go php sql gradle smali")
        }

        fun of(name: String, isDirectory: Boolean): IconCategory =
            if (isDirectory) FOLDER
            else byExtension[name.substringAfterLast('.', "").lowercase()] ?: OTHER
    }
}
