package hearspace.viewer

import hearspace.core.audio.BinauralRenderer
import hearspace.core.audio.Hrtf
import hearspace.core.replay.DemoSpeech
import hearspace.core.replay.SpeechVoice
import hearspace.core.replay.VideoDemoSettings
import hearspace.core.replay.VideoScene
import hearspace.core.replay.VideoSceneRunner
import hearspace.core.types.ConfigLoader
import hearspace.core.types.JsonArray
import hearspace.core.types.JsonNumber
import hearspace.core.types.JsonObject
import hearspace.core.types.JsonString
import hearspace.core.types.MiniJson
import java.io.File

/**
 * 영상 데모(M73): `tools/demo/scenes/` 아래 장면 파일마다 앱 설정 층으로 소리를 만들어 `videodemo.json` outDir에
 * `<장면>.wav`(2채널 16 bit)와 `<장면>.json`(말 시간표 등)을 쓴다. 말 소리는 중계 말 소리 모음(S10 TTS)을 쓴다.
 * 재현 장면(차)은 core 재현 실행기를, 녹화 세션 장면(`session` 키, 신호)은 PC 재생을 쓴다([sessionScene]).
 * 영상과 합치기·구간 자르기는 `python tools/demo/video_demo.py`.
 *
 * `./gradlew :viewer:videoDemo [-Pscene=<id>]`
 */
fun main(args: Array<String>) {
    val opt = args.associate { it.substringBefore('=') to it.substringAfter('=', "") }
    val demo = File(Repo.root, "tools/demo")
    val settingsText = File(demo, "videodemo.json").readText()
    val settings = VideoDemoSettings.parse(settingsText)
    val layers = RelayFiles.appLayers()
    val config = ConfigLoader.load(layers.first(), layers.drop(1))
    val hrtf = ReplayRunner.loadHrtf()
    val relay = RelayFiles.settings()
    val clips = RelayClips.load(File(relay.clipDir).let { if (it.isAbsolute) it else File(Repo.root, relay.clipDir) }, config.audio.sampleRate)
    val outDir = ((MiniJson.parse(settingsText) as JsonObject).fields["outDir"] as JsonString).value
    val out = File(outDir).let { if (it.isAbsolute) it else File(Repo.root, outDir) }.apply { mkdirs() }
    val only = opt["scene"]?.takeIf { it.isNotEmpty() }
    val files = File(demo, "scenes").listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }
    for (f in files) {
        val text = f.readText()
        val o = MiniJson.parse(text) as JsonObject
        if ("session" in o.fields) {
            if (only == null || (o.fields["id"] as JsonString).value == only) sessionScene(o, layers, hrtf, clips, out)
            continue
        }
        val scene = VideoScene.parse(text)
        if (only != null && scene.id != only) continue
        val runner = VideoSceneRunner(scene, config, settings, hrtf, { clips[RelayClips.name(it)] })
        val r = runner.run()
        writeStereoWav(File(out, "${scene.id}.wav"), r.audio, r.sampleRate)
        File(out, "${scene.id}.json").writeText(VideoSceneRunner.timelineJson(scene, r))
        println("video demo ${scene.id}: %.2f s, %d screen changes -> %s".format(r.audio.size / 2.0 / r.sampleRate, r.screens.size, Repo.relative(out)))
        for (s in r.speech) println("  say %6.2f–%6.2f s  %s".format(s.startNs / 1e9, s.endNs / 1e9, s.text))
        for ((t, sc) in r.screens) println("  screen %6.2f s  %s %s %s".format(t / 1e9, sc.title ?: "", (sc.visual as? hearspace.core.screen.UserScreen.Visual.Arrow)?.let { "arrow %.0f° %s".format(it.azimuthDeg, if (it.stop) "STOP" else "") } ?: sc.visual.toString(), sc.label ?: ""))
        if (runner.missing.isNotEmpty()) println("  WARNING speech clips missing: ${runner.missing}")
    }
}

/**
 * 녹화 세션 장면(M73 설계 3.1·3.2절): 앱 설정 층 + 장면의 `config` 덮어쓰기로 세션 전체를 PC 재생하고, 블록마다 낸 안내 출력을
 * 재현 실행기와 같은 [SpeechVoice]로 다시 렌더해 말을 섞는다(`obstacleSounds: false`면 장애물 음원 없이). 말은 상황 판단이 낸 시각 이후 첫 블록에 시작하고, 다음 말이 끊는다
 * (PC 녹화 재생기와 같은 규칙). 시간표 시각은 첫 블록(WAV 0 s)부터이고, `originNs`는 그 블록의 세션 시각(frames.csv sysElapsedNs 시계)이다.
 */
private fun sessionScene(o: JsonObject, layers: List<String>, hrtf: Hrtf, clips: Map<String, FloatArray>, out: File) {
    val id = (o.fields["id"] as JsonString).value
    val session = Sessions.resolve((o.fields["session"] as JsonString).value)
    val overrides = (o.fields["config"] as? JsonObject)?.let { MiniJson.write(it) } ?: "{}"
    // false면 장애물 음원(바닥 펄스·머리 높이 음)만 렌더에서 뺀다. 재생·상황 판단·말 시각은 그대로(M73 결과 검토: 151452 노면 헛 장애물)
    val obstacleSounds = (o.fields["obstacleSounds"] as? hearspace.core.types.JsonBool)?.value ?: true
    val wall = System.nanoTime()
    val r = ReplayRunner.run(session, overrides, hrtf, layers = layers)
    val rate = r.config.audio.sampleRate
    val n = r.config.audio.blockSize
    val renderer = BinauralRenderer(r.config, hrtf)
    val voice = SpeechVoice(r.config)
    val ut = r.speech.sortedBy { it.tNs }
    val said = ArrayList<DemoSpeech>()
    val missing = LinkedHashSet<String>()
    val pcm = FloatArray(r.blocks.size * 2 * n)
    val buf = FloatArray(2 * n)
    var next = 0
    for ((i, b) in r.blocks.withIndex()) {
        while (next < ut.size && ut[next].tNs <= b.tNs) {
            val u = ut[next++]
            val c = clips[RelayClips.name(u.text)]
            if (c == null) missing += u.text
            said.lastOrNull()?.let { p -> if (p.endNs > b.tNs) said[said.lastIndex] = p.copy(endNs = b.tNs) }
            said += DemoSpeech(b.tNs, b.tNs + (c?.size ?: 0) * 1_000_000_000L / rate, u.text, u.priority)
            voice.say(c, u.priority)
        }
        voice.render(renderer, if (obstacleSounds) b.g else b.g.copy(commands = emptyList()), buf)
        System.arraycopy(buf, 0, pcm, i * 2 * n, 2 * n)
    }
    val t0 = r.blocks.first().tNs
    // 블록이 빈틈없이 이어져야 WAV 시각 = 세션 시각 − t0
    val gapMs = (r.blocks.last().tNs - t0) / 1e6 - (r.blocks.size - 1) * n * 1000.0 / rate
    writeStereoWav(File(out, "$id.wav"), pcm, rate)
    fun s(ns: Long) = JsonNumber(Math.round((ns - t0) / 1e6) / 1000.0)
    File(out, "$id.json").writeText(MiniJson.write(JsonObject(linkedMapOf(
        "id" to JsonString(id), "title" to (o.fields["title"] ?: JsonString(id)),
        "durationS" to JsonNumber(r.blocks.size * n.toDouble() / rate), "originNs" to JsonNumber(t0.toDouble()),
        "speech" to JsonArray(said.map { JsonArray(listOf(s(it.startNs), s(it.endNs), JsonString(it.text), JsonNumber(it.priority.toDouble()))) }),
    )), pretty = false))
    println("video demo $id: ${session.name}, %.2f s, replay %.0f s, block timing drift %.1f ms -> %s"
        .format(r.blocks.size * n.toDouble() / rate, (System.nanoTime() - wall) / 1e9, gapMs, Repo.relative(out)))
    for (u in said) println("  say %6.2f–%6.2f s  %s".format((u.startNs - t0) / 1e9, (u.endNs - t0) / 1e9, u.text))
    if (missing.isNotEmpty()) println("  WARNING speech clips missing: $missing")
}

/** 2채널 교차 ±1 → 16-bit PCM WAV(중계 서버·사운드팩과 같은 변환). */
private fun writeStereoWav(f: File, x: FloatArray, rate: Int) {
    val data = ByteArray(x.size * 2)
    for (i in x.indices) {
        val s = (x[i].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt()
        data[2 * i] = s.toByte(); data[2 * i + 1] = (s shr 8).toByte()
    }
    val h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    h.put("RIFF".toByteArray()).putInt(36 + data.size).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2)
        .putInt(rate).putInt(rate * 4).putShort(4).putShort(16).put("data".toByteArray()).putInt(data.size)
    f.outputStream().use { it.write(h.array()); it.write(data) }
}
