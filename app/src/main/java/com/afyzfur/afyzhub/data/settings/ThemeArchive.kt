package com.afyzfur.afyzhub.data.settings

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import java.io.*
import java.util.UUID
import java.util.zip.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val MB = 1024*1024
private val fontPath = Regex("fonts/[0-9]{1,2}\\.(ttf|otf)")
private val picturePath = Regex("images/[0-9]{1,2}\\.jpg")
private fun InputStream.bounded(out:OutputStream,limit:Int):Int {
    val buffer = ByteArray(16384)
    var total=0
    while(true) {
        val n=read(buffer)
        if(n<0) return total
        total+=n
        require(total<=limit) { "主题或资源过大" }
        out.write(buffer,0,n)
    }
}

/** Read the family name from the bounded SFNT name table, not the SAF path. */
internal fun fontName(file:File):String {
    val family = RandomAccessFile(file,"r").use { f ->
        val signature=f.readInt()
        require(signature==0x00010000 || signature==0x4f54544f) { "仅支持有效 TTF / OTF 字体" }
        val count=f.readUnsignedShort()
        require(count in 1..256)
        for(i in 0 until count) {
            f.seek(12L+i*16)
            if(f.readInt()!=0x6e616d65) continue
            f.skipBytes(4)
            val start=f.readInt().toLong()
            f.seek(start+2)
            val records=f.readUnsignedShort()
            val strings=f.readUnsignedShort()
            for(j in 0 until minOf(records,512)) {
                f.seek(start+6L+j*12)
                val platform=f.readUnsignedShort()
                f.skipBytes(4)
                val id=f.readUnsignedShort()
                val len=f.readUnsignedShort()
                val offset=f.readUnsignedShort()
                if((platform==0 || platform==3) && (id==1 || id==16) && len in 2..256) {
                    f.seek(start+strings+offset)
                    val name=String(ByteArray(len).also { f.readFully(it) },Charsets.UTF_16BE).trim()
                    if(name.isNotEmpty()) return@use name.take(64)
                }
            }
        }
        "本地字体"
    }
    requireNotNull(Typeface.Builder(file).build()) { "字体无法加载" }
    return family
}
internal fun importFont(context:Context,uri:Uri):Pair<String,String> {
    val dir=File(context.filesDir,"fonts").apply { mkdirs() }
    val tmp=File.createTempFile("read",".tmp",dir)
    try {
        requireNotNull(context.contentResolver.openInputStream(uri)).use { input -> tmp.outputStream().use { input.bounded(it,24*MB) } }
        val name=fontName(tmp)
        val ext=if(tmp.inputStream().use { it.read() }==79) "otf" else "ttf"
        val dest=File(dir,"${UUID.randomUUID()}.$ext")
        check(tmp.renameTo(dest))
        return dest.absolutePath to name
    } finally { tmp.delete() }
}

@Serializable
internal data class ThemeDocument(val version:Int,val name:String,val appearance:Fields,val omitted:List<String>)
internal data class Candidate(val name:String,val values:Fields,val fonts:Fields,val missing:List<String>,val folder:File) {
    /** Only referenced, validated, immutable files are copied. No private path from JSON is used. */
    fun install(context:Context,chosen:Fields,created:MutableList<File>):Pair<Fields,Fields> {
        val paths=mutableMapOf<String,String>()
        val installed=chosen.mapValues { (_,v) ->
            if(!v.startsWith(folder.absolutePath+File.separator)) v else paths.getOrPut(v) {
                val src=File(v)
                val dir=File(context.filesDir,if(v in fonts) "fonts" else "images").apply { mkdirs() }
                val dest=File(dir,"${UUID.randomUUID()}.${src.extension}")
                created.add(dest)
                src.copyTo(dest)
                dest.absolutePath
            }
        }
        return installed to fonts.filterKeys { it in paths }.mapKeys { paths.getValue(it.key) }
    }
}
internal object ThemeArchive {
    fun write(root:File,out:OutputStream,name:String,values:Fields,resources:Set<String> = emptySet()) {
        val omitted=mutableListOf<String>()
        val files=mutableMapOf<File,String>()
        val source=values.filterKeys { it in schema }
        val data=buildMap<String,String> {
            for(field in fields) {
                val v=source[field.key] ?: continue
                if(field.accepts(v)) { put(field.key,v); continue }
                val font=field.kind=="font"
                require(font || field.kind=="image")
                val group=if(font) "fonts" else if(field.key.endsWith("wall")) "wall" else field.key
                if(group !in resources) { omitted.add(field.key); continue }
                val dir=if(font) "fonts" else "images"
                val file=File(v).canonicalFile
                require(file.parentFile==File(root,dir).canonicalFile && file.isFile) { "资源不存在" }
                val path=files.getOrPut(file) { "$dir/${files.size}.${file.extension}" }
                require(if(font) fontPath.matches(path) else picturePath.matches(path))
                put(field.key,path)
            }
        }
        require(files.keys.sumOf { it.length() }<=47L*MB)
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("theme.json"))
            zip.write(Json.encodeToString(ThemeDocument(1,name.take(48),data,omitted)).toByteArray())
            zip.closeEntry()
            for((file,path) in files) {
                zip.putNextEntry(ZipEntry(path)); file.inputStream().use { it.bounded(zip,24*MB) }; zip.closeEntry()
            }
        }
    }
    fun read(cache:File,input:InputStream):Candidate {
        val dir=File(cache,"preview-${UUID.randomUUID()}")
        check(dir.mkdirs())
        try {
            val archive=File(dir,"package.zip")
            archive.outputStream().use { input.bounded(it,50*MB) }
            val assets=mutableMapOf<String,File>()
            var remaining=48*MB
            ZipFile(archive).use { zip ->
                require(zip.size() in 1..11)
                for(e in zip.entries()) {
                    val key=e.name
                    require(!e.isDirectory && key !in assets && (key=="theme.json" || fontPath.matches(key) || picturePath.matches(key))) { "非法资源路径" }
                    val file=File(dir,"${assets.size}.${key.substringAfterLast('.')}")
                    val limit=when { key=="theme.json" -> 128*1024; fontPath.matches(key) -> 24*MB; else -> 8*MB }
                    require(e.size in 1..minOf(remaining,limit).toLong())
                    val crc=CRC32()
                    val size=CheckedInputStream(zip.getInputStream(e),crc).use { stream -> file.outputStream().use { stream.bounded(it,minOf(remaining,limit)) } }
                    require(size.toLong()==e.size && crc.value==e.crc)
                    remaining-=size
                    assets[key]=file
                }
            }
            archive.delete()
            val doc=Json.decodeFromString<ThemeDocument>(assets.getValue("theme.json").readText())
            require(doc.version==1 && doc.name.length in 1..48 && doc.appearance.isNotEmpty()) { "主题版本或内容不支持" }
            val fonts=mutableMapOf<String,String>()
            val missing=doc.omitted.map { schema.getValue(it).title }.toMutableList()
            val values=buildMap<String,String> {
                for((key,value) in doc.appearance) {
                    val field=schema.getValue(key)
                    if(field.accepts(value)) { put(key,value); continue }
                    val font=field.kind=="font"
                    require(if(font) fontPath.matches(value) else field.kind=="image" && picturePath.matches(value))
                    val file=assets[value]
                    if(file==null) { missing.add(field.title); continue }
                    if(font) fonts[file.absolutePath]=fontName(file) else {
                        val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                        BitmapFactory.decodeFile(file.path,opts)
                        require(opts.outMimeType=="image/jpeg" && opts.outWidth in 1..1920 && opts.outHeight in 1..1920)
                        requireNotNull(BitmapFactory.decodeFile(file.path)).recycle()
                    }
                    put(key,file.absolutePath)
                }
            }
            require(values.isNotEmpty() && assets.keys.all { it=="theme.json" || it in doc.appearance.values })
            return Candidate(doc.name,values,fonts,missing.distinct(),dir)
        } catch(error:Exception) { dir.deleteRecursively(); throw error }
    }
}
