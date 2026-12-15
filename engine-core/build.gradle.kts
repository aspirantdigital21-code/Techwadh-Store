plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(17) }
dependencies { testImplementation("junit:junit:4.13.2") }

tasks.test {
    providers.environmentVariable("TERRA_NATIVE_TEST_LIB").orNull?.let { systemProperty("java.library.path", it) }
}
