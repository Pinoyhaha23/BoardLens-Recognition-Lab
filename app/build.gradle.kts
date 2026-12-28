import java.net.URL
plugins {
 id("com.android.application")
 id("org.jetbrains.kotlin.android")
 id("org.jetbrains.kotlin.plugin.compose")
}
android {
 namespace="com.boardlens.recognitionlab"
 compileSdk=35
 defaultConfig {
  applicationId="com.boardlens.recognitionlab"
  minSdk=24
  targetSdk=35
  versionCode=2
  versionName="0.2.0-ai"
  ndk{abiFilters+=listOf("arm64-v8a")}
 }
 buildFeatures{compose=true}
 compileOptions{sourceCompatibility=JavaVersion.VERSION_17;targetCompatibility=JavaVersion.VERSION_17}
 kotlinOptions{jvmTarget="17"}
}
val aiModels=mapOf("corner_detector.onnx" to 12_000_000L,"piece_detector.onnx" to 12_000_000L,"physical_classifier.onnx" to 1_000_000L)
val downloadPhysicalAiModels by tasks.registering{
 val dir=layout.projectDirectory.dir("src/main/assets/models").asFile
 outputs.files(aiModels.keys.map{dir.resolve(it)})
 doLast{
  dir.mkdirs()
  for((name,minBytes) in aiModels){
   val target=dir.resolve(name)
   if(!target.exists()||target.length()<minBytes){
    val temp=target.resolveSibling("$name.download")
    val url="https://raw.githubusercontent.com/shivanshbtr/Let-It-Chessify-apk/main/android/app/src/main/assets/models/$name"
    val conn=URL(url).openConnection().apply{connectTimeout=30000;readTimeout=180000;setRequestProperty("User-Agent","BoardLens-Recognition-Lab")}
    conn.getInputStream().use{input->temp.outputStream().use{output->input.copyTo(output)}}
    require(temp.length()>=minBytes){"Downloaded model $name is too small (${temp.length()} bytes)."}
    if(target.exists())target.delete()
    check(temp.renameTo(target)){"Could not install model asset $name."}
   }
  }
 }
}
tasks.named("preBuild").configure{dependsOn(downloadPhysicalAiModels)}
dependencies{
 implementation(platform("androidx.compose:compose-bom:2025.02.00"))
 implementation("androidx.activity:activity-compose:1.10.0")
 implementation("androidx.core:core-ktx:1.15.0")
 implementation("org.opencv:opencv:4.10.0")
 implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
 implementation("androidx.compose.material3:material3")
 implementation("androidx.compose.ui:ui")
 implementation("androidx.compose.foundation:foundation")
 debugImplementation("androidx.compose.ui:ui-tooling")
}