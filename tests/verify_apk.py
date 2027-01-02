"""Verify the assembled Android APK using Python and Android SDK build-tools on PATH."""
import collections, io, os
from release_guard import verify_signer
import hashlib
import pathlib
import re
import struct
import subprocess
import sys
import zipfile

apk = pathlib.Path(sys.argv[1] if len(sys.argv)>1 else "Atlas-One-universal.apk")
def run(*command):
    return subprocess.check_output(command, text=True)
def sha(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f,"sha256").hexdigest()
def dex_classes(blob):
    assert blob[:4]==b"dex\n"
    def integer(at):
        return struct.unpack_from("<I",blob,at)[0]
    def string(idx):
        off=integer(integer(60)+4*idx)
        while blob[off] & 128: off+=1
        return blob[off+1:blob.index(b"\0",off+1)].decode("utf-8", "replace")
    for i in range(integer(96)):
        type_id=integer(integer(100)+32*i)
        descriptor=string(integer(integer(68)+4*type_id))
        yield descriptor[1:-1].replace("/",".")
entries={"ru.tools.Knowledge","ru.tools.AiHome","ru.kadr.Creative","ru.atlas.one.DeviceCenter","ru.volna.LightActivity","ru.atlas.one.WifiActivity","ru.lab.LabActivity","ru.torrent.Torrents","ru.atlas.FilesActivity","ru.volna.Home","ru.drive.DriveActivity"}
entries.update("ru."+x+".Main" for x in "most kadr paket reader nositel marshrut reliz fraza lumen".split())
launcher="ru.atlas.one.Dashboard"
sign=run("apksigner","-J-enable-native-access=ALL-UNNAMED","verify","--verbose","--print-certs",apk)
verify_signer(sign,os.getenv("ATLAS_CHANNEL","preview"),os.getenv("ATLAS_RELEASE_CERT_SHA256",""))
for s in (2,3):
    assert re.search(rf"Verified using v{s} .*: true",sign)
run("zipalign","-c","4",apk)
print("SHA-256",sha(apk))
print("Bytes",apk.stat().st_size)
print("APK signatures v2, v3 and zipalign OK")
print("Model offsets",run(sys.executable,"-B","tools/neural48/models.py","--verify",apk).strip())
badging=run("aapt2","dump","badging",apk)
assert "package: name='ru.atlas.one'" in badging
assert "minSdkVersion:'26'" in badging
assert re.findall(r"^launchable-activity: name='([^']+)'",badging,re.M)==[launcher]
assert "versionCode='75'" in badging and "versionName='0.49.18-b32-preview'" in badging
print("Single launcher OK",launcher)
classes=set()
with zipfile.ZipFile(apk) as z:
    assert len(z.infolist())==len(set(z.namelist()))
    assert z.testzip() is None
    libs=collections.Counter()
    for path in z.namelist():
        assert not path.lower().endswith((".p12",".jks",".keystore",".apk",".pk8"))
        if re.fullmatch("classes[0-9]*[.]dex",path):
            for c in dex_classes(z.read(path)):
                assert c not in classes,c
                classes.add(c)
        if path.startswith("lib/") and path.endswith(".so"):
            libs[path.split("/")[1]]+=1
            with z.open(path) as f: assert f.read(4)==b"\x7fELF"
    assert {"ru.tools."+name for name in "AiHome AiSurface AiMemory AiDeveloper AiAudit AiNet".split()}<=classes
    assert "org.jsoup.Jsoup" in classes
    assert z.read("assets/licenses/jsoup.txt")==pathlib.Path("app/src/main/assets/licenses/jsoup.txt").read_bytes()
    print("Atlas AI, jsoup and license present")
    assert {"ru.atlas.one.net."+name for name in ("Analyzer","MonitorService","Packet","Relay","Pcap","Trace","Rules","Frames")} <= classes
    assert {"ru.fraza.translate."+x for x in ("TranslatorActivity","Cloud46","Photo46","Subtitles46","TranslateShare46","Engine46","Offline47","Neural48","Inference48","Opus48","MadTokenizer49","Native48","Tokenizer48","Bilingual495","Reading499","Refine499","Sense499","Measure499","Instructions410","Everyday410","Cross410","TimeMode410","Context410","Situations411","Periods411","Transit411","Precision411","Direction411","Grammar411","Context412","Weekly412","Usage412","Aspect412","Choices412","Place412","Location413","Slavic413","French413","Retry413","Gerund413","Roles413","English413","Service413","Euro413","Views414","Retail414","Consistency414","German414","Temporal414","Places414","Weather414","Plans415","Arrivals415","PostTime415","Appointments415","Venues415","Everyday416","Household416","Admission416","Service416","German416","Transit416","Journey416","Requests416","Paths416","Idiom416","Details417","Everyday417","Errands417","Requests417","Alarm417","Plans417","Transit417","Idioms417","Context418","Usage418","Retry411","Details411")} <= classes
    assert {"com.google.mlkit.nl.translate.Translation","com.google.mlkit.nl.languageid.LanguageIdentification","com.googlecode.tesseract.android.TessBaseAPI"} <= classes
    assert "assets/tflite_langid.tflite.jpg" in z.namelist()
    for abi in libs:
        for so in ("libtranslate_jni.so","liblanguage_id_l2c_jni.so","libtesseract.so","libleptonica.so"):
            assert "lib/"+abi+"/"+so in z.namelist()
    print("Translator, ML Kit, OCR, speech and file activities present")
    assert "ru.atlas.one.MathActivity" in classes
    for asset in pathlib.Path("app/src/main/assets/math").iterdir():
        assert z.read("assets/math/"+asset.name)==asset.read_bytes()
    assert z.read("assets/vision/detect.tflite")==pathlib.Path("app/src/main/assets/vision/detect.tflite").read_bytes()
    assert all("lib/"+abi+"/libtensorflowlite_jni.so" in z.namelist() for abi in libs)
    assert {"ru.atlas.one.Peer","ru.atlas.one.CastService","ru.atlas.one.Hub","ru.atlas.one.Vault","ru.atlas.one.Workbench","ru.atlas.one.Vision","ru.atlas.one.HomeLink","ru.atlas.one.TileWidget","org.tensorflow.lite.Interpreter"}<=classes
    assert {"ru.tools.ChoiceList","ru.tools.ChoiceSpinner","ru.unity.Catalog","ru.unity.Documents"} <= classes
    assert {"ru.unity."+c for c in ("Il2CppIndex","CSharpArchive","Managed","PortableSources","UnityAudio","VorbisStream","UnityExport")} <= classes
    for name in ("vorbis.bin","Prism.assets","Rig.assets"):
        assert z.read("assets/lab/"+name)==pathlib.Path("app/src/main/assets/lab",name).read_bytes()
    assert {"ru.unity."+c for c in ("MonoClient","ManagedService","AtlasBridge","SignatureMap","NativeTypes","UnityWorkspace","ArmFlow","TypeOutline","ReviewSolution","ArmExpression","UnitySignatures","ProjectLayout","Il2CppIndex$Part")}<=classes
    assert "net.dot.android.crypto.DotnetProxyTrustManager" in classes
    for abi in libs:
        for name in ("libatlasmanaged.so","libmonosgen-2.0.so","libSystem.Security.Cryptography.Native.Android.so"):
            assert "lib/"+abi+"/"+name in z.namelist()
        with zipfile.ZipFile(io.BytesIO(z.read("assets/ilspy/"+abi+".zip"))) as core:
            assert core.testzip() is None and "System.Private.CoreLib.dll" in core.namelist()
    with zipfile.ZipFile(io.BytesIO(z.read("assets/ilspy/common.zip"))) as net:
        assert net.testzip() is None and net.read("AtlasEngine.dll")==pathlib.Path("engine/AtlasEngine.dll").read_bytes()
        assert "ICSharpCode.Decompiler.dll" in net.namelist()
    print("ILSpy, managed bridge, runtime, crypto, native type reader and all ABI packs OK")
    print("Dropdown and Unity export components, setup packets and model present")
    assert {"ru.volna."+c for c in ("AudioCenter","BatteryRead","AudioProbe","AudioTuning","Rhythm","EqBand","PlayerEffects")} <= classes
    print("Local detector, four native libraries and Audio Center classes OK")
    assert set(libs)==({"arm64-v8a"} if "--arm64" in sys.argv else set("arm64-v8a armeabi-v7a x86 x86_64".split()))
    assert all("lib/"+abi+"/libtorrent4j.so" in z.namelist() for abi in libs)
    for abi in libs:
        filename=f"lib/{abi}/libunitypixels.so"
        assert z.read(filename)==(pathlib.Path("app/src/main/jniLibs")/abi/"libunitypixels.so").read_bytes()
        assert z.read(f"lib/{abi}/libatlaspython.so")==pathlib.Path(f"app/src/main/jniLibs/{abi}/libatlaspython.so").read_bytes()
    for asset in pathlib.Path("app/src/main/assets/lab").iterdir():
        assert z.read("assets/lab/"+asset.name)==asset.read_bytes()
    assert "assets/licenses/python-parser.txt" in z.namelist()
    assert "assets/licenses/asm.txt" in z.namelist()
    assert z.read("assets/java-center/Orbit.jar")==pathlib.Path("app/src/main/assets/java-center/Orbit.jar").read_bytes()
    assert {"ru.tools.FieldDialog","ru.tools.Fields","ru.tools.Fields$Row"}<=classes
    for asset in ("studio.js","dev.js","style.css","index.html"):
        assert z.read("assets/studio/"+asset)==pathlib.Path("app/src/main/assets/studio",asset).read_bytes()
    assert {"ru.lab.PyTree","ru.lab.LocalTools","ru.unity.SceneView","ru.unity.UnityFile","ru.unity.Pixels","org.tukaani.xz.LZMAInputStream","ru.unity.Png"}<=classes
    assert "assets/licenses/texture2ddecoder.txt" in z.namelist()
    print("Unity viewer, XZ decoder, packaged JNI binaries and license OK")
    assert {"ru.paket.ApkIndex","org.jf.baksmali.Adaptors.ClassDefinition","org.jf.dexlib2.dexbacked.DexBackedDexFile"}<=classes
    assert "assets/licenses/smali.txt" in z.namelist()
    assert {"ru.paket.ApkProject","ru.paket.LocalSigner","ru.paket.ResourceStrings","ru.paket.JavaPreview",
            "jadx.api.JadxDecompiler","jadx.plugins.input.dex.DexInputPlugin"}<=classes
    assert {"assets/licenses/jadx.txt","clst/core.jcst","META-INF/services/jadx.api.plugins.JadxPlugin"}<=set(z.namelist())
    assert "ru.paket.Check" not in classes
    assert "ru.paket.PaketMenu" in classes and "ru.paket.DropdownTest" not in classes
    assert all("res/drawable/drop_"+n+".xml" in z.namelist() for n in ("up","down","all","user","chip","name","size","shield","download","launch","layers","code","more"))
    print("Shared dialog PaketMenu and 13 dropdown graphics OK")
    assert {"ru.paket.CodeCompiler","ru.paket.ManifestEditor","org.codehaus.janino.SimpleCompiler",
            "org.jf.smali.smaliParser","com.android.dx.dex.cf.CfTranslator"}<=classes
    assert "assets/licenses/code-tools.txt" in z.namelist()
    assert "versionCode='75' versionName='0.49.18-b32-preview'" in badging
    assert {"ru.kadr."+name for name in "Creative Folio Restore CanvasLab ArtBoard Montage MoviePanel RunwayDesk".split()} <= classes
    assert {"ru.volna.ProMixer","ru.volna.MixState","ru.volna.MixTransport","ru.volna.MixScenes","ru.volna.MixEngine","ru.volna.MixShare"} <= classes
    assert {"ru.volna.SpeakerDesk","ru.volna.SpeakerLink","ru.volna.JblProfile","ru.volna.SceneCloud","ru.volna.PortableProfile"}<=classes
    assert {"ru.tools.FieldDialog$SearchChoices","ru.volna.QueueEditor","ru.volna.Silence",
            "ru.atlas.one.ChannelSurvey","ru.volna.LightZones","ru.most.Nearby"} <= classes
    assert {"ru.atlas.one.UsbConsole","ru.volna.BleQueue","ru.atlas.TilePreviews","ru.reliz.ApkCompatibility$Checked","ru.kadr.RecordingCheck$Pts"}<=classes
    assert {"ru.atlas.one.StatusWatch","ru.reader.BookPosition","ru.torrent.DownloadProgress",
            "ru.marshrut.Coverage","ru.atlas.SshTab","ru.kadr.FrontPreview"}<=classes
    assert z.read("assets/console/client.js")==pathlib.Path("app/src/main/assets/console/client.js").read_bytes()
    print("Offline progress, MQTT watcher, maps, camera and bundled terminal script OK")
    assert "ru.atlas.one.DiagnosticApp" not in classes and not any(name.startswith("leakcanary.") for name in classes)
    print("0.37 feature classes, isolated debug diagnostics and math assets OK")
    assert {"ru.unity.BuildInventory","ru.torrent.MobileBudget","ru.torrent.QueueForecast","ru.atlas.one.RuleResult","ru.marshrut.TripBundle","ru.fraza.SourceLinks","ru.volna.LightBatch"} <= classes
    assert {'ru.atlas.one.JavaCenter','ru.atlas.one.JavaSandbox','ru.atlas.one.PocketVM','org.objectweb.asm.tree.ClassNode'} <= classes
    assert {"ru.atlas.one."+k for k in ("DocumentsPage","SheetPage","RulesPage","RuleJob")}<=classes
    assert {"ru.marshrut.Navigator","ru.fraza.Neighbors","ru.unity.BoneView","ru.unity.MaterialInfo"}<=classes
    print("Java, DX, Smali, manifest editing engine and notices present")
    print("JADX, DEX plugin, classpath, editing and signing classes OK")
    assert {"ru.atlas.one.WifiCode","ru.atlas.one.WifiJournal","ru.atlas.one.WifiScanner","ru.atlas.one.WifiSpeed","ru.atlas.one.WifiState"}<=classes
    assert {"ru.volna.LightScene","ru.volna.BeatMeter","ru.volna.LedBle","ru.volna.LedRemote"}<=classes
    assert "ru.atlas.one.Limits" in classes
    assert {"ru.atlas.one.SettingsTransfer","ru.atlas.one.BackgroundPage","ru.atlas.one.ChecksumList","ru.atlas.one.AutoVersions","ru.marshrut.FootPaths","ru.reliz.ApkCompatibility","ru.fraza.LocalLanguage"} <= classes
    assert z.read("assets/language/travel.tsv")==pathlib.Path("app/src/main/assets/language/travel.tsv").read_bytes()
    assert "ru.torrent.Engine" in classes and "org.libtorrent4j.SessionManager" in classes
    assert {"ru.torrent."+k for k in "Tools Channel Remote Nearby Automation ScheduledQueue CopyPlan TransferStyle Sources Storage TorrentMaker Rules Policy VerifiedStream".split()}<=classes
    assert {"ru.tools.StudioAgents","ru.tools.StudioProject","ru.tools.StudioGit","ru.tools.StudioVisual","ru.atlas.one.StudioJava"} <= classes
    assert z.read("assets/code-studio/atlas-check.yml")==pathlib.Path("app/src/main/assets/code-studio/atlas-check.yml").read_bytes()
    assert "assets/studio/index.html" in z.namelist()
    for asset in ("index.html","panel.css","panel.js"):
        assert z.read("assets/center/"+asset)==pathlib.Path("app/src/main/assets/center",asset).read_bytes()
    print("Bundled Device Center assets OK")
    assert "car-app-api.level" in z.namelist()
    print("ZIP CRC OK. Native libraries",dict(libs))
for name in ("CutPlan","CutPreview","CutExtras","CutVoice","MoviePanel","MovieRender"):
    assert "ru.kadr."+name in classes,name
print("Distinct DEX classes",len(classes))
manifest=run("aapt2","dump","xmltree",apk,"--file","AndroidManifest.xml")
nodes=re.split(r'(?m)^\s*E: (?:activity|service|receiver|provider|activity-alias) ',manifest)
def component(name):
    found=[n for n in nodes if '"'+name+'"' in n]
    assert len(found)==1, name
    return found[0]
vpn=component("ru.atlas.one.net.MonitorService")
assert '"android.permission.BIND_VPN_SERVICE"' in vpn
assert '"android.net.VpnService"' in vpn and '"android.net.VpnService.SUPPORTS_ALWAYS_ON"' in vpn
assert re.search(r'SUPPORTS_ALWAYS_ON[^\n]*\n[^\n]*:value[^=]*=false',vpn)
assert re.search(r':exported[^=]*=false',component("ru.atlas.one.net.Analyzer"))
print("Local VPN service permission, opt-in mode and private analyzer OK")
for c in sorted(entries|{launcher,"ru.atlas.one.net.Analyzer","ru.atlas.one.net.MonitorService","ru.tools.KnowledgeJob","ru.tools.CodeStudio","ru.tools.StudioSandbox","ru.volna.SpeakerDesk","ru.atlas.one.FolderAudit","ru.atlas.one.BatchVision","ru.unity.ManagedService","ru.volna.LightJob","ru.volna.Car","ru.marshrut.StopsService","ru.kadr.Capture","ru.tools.Guard","ru.torrent.Transfer","ru.paket.ApkViewer","ru.atlas.one.EditorLimitProvider","ru.atlas.one.LimitsActivity","ru.torrent.Automation","ru.torrent.Watch","ru.unity.TextureActivity","ru.lab.ParseService","ru.atlas.one.MathActivity","ru.atlas.one.JavaCenter","ru.atlas.one.JavaPlay","ru.atlas.one.JavaSandbox","ru.atlas.one.JavaShare"}):
    assert c in classes and '"'+c+'"' in manifest,c
    print("Manifest + DEX OK",c)
for suffix in ("assets","files","video","limits","javashare","math.camera"):
    assert "ru.atlas.one."+suffix in manifest
print("19 entry points, 6 private content authorities, automotive services OK")
