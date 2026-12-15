package de.khplay

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

// One complete album per file. Android may reclaim cacheDir under storage pressure.
internal class AlbumCache(cacheDir: File) {
    private val directory = cacheDir.resolve("albums-v1")

    private fun file(url: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(url.albumUrl().toByteArray())
        return directory.resolve(hash.joinToString("") { "%02x".format(it) })
    }

    private fun DataOutputStream.writeAlbum(album: Album) {
        writeUTF(album.name)
        writeUTF(album.url)
        writeUTF(album.artist)
        writeUTF(album.cover)
    }

    private fun DataInputStream.readAlbum() = Album(readUTF(), readUTF(), readUTF(), readUTF())

    fun read(url: String): AlbumDetails? = runCatching {
        DataInputStream(file(url).inputStream().buffered()).use { input ->
            val album = input.readAlbum()
            require(album.url == url)
            val year = input.readUTF()
            val songs = List(input.readInt().also { require(it in 1..100_000) }) {
                Song(input.readUTF(), input.readUTF(), input.readUTF(), album)
            }
            val related = List(input.readInt().also { require(it in 0..10_000) }) { input.readAlbum() }
            AlbumDetails(album, songs, related, year)
        }
    }.getOrNull()

    fun store(details: AlbumDetails) {
        if (details.songs.isEmpty()) return
        // An interrupted write or a full disk must leave the previous copy usable.
        runCatching {
            directory.mkdirs()
            val temp = File.createTempFile("album", ".tmp", directory)
            try {
                DataOutputStream(temp.outputStream().buffered()).use { out ->
                    out.writeAlbum(details.album)
                    out.writeUTF(details.year)
                    out.writeInt(details.songs.size)
                    details.songs.forEach {
                        out.writeUTF(it.name)
                        out.writeUTF(it.time)
                        out.writeUTF(it.url)
                    }
                    out.writeInt(details.related.size)
                    details.related.forEach { out.writeAlbum(it) }
                }
                Files.move(temp.toPath(), file(details.album.url).toPath(), StandardCopyOption.ATOMIC_MOVE)
            } finally {
                temp.delete()
            }
        }
    }
}
