package urokplan.integration

import org.junit.jupiter.api.Test
import java.io.File
import java.net.URLClassLoader
import java.util.concurrent.TimeUnit
import java.util.jar.JarFile
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExecutableJarTest {
    @Test
    fun `every standalone jar has its application entry point and grpc providers`() {
        val root = System.getProperty("service.jar.root")
        listOf("identity", "relationships", "courses", "scheduling", "billing", "learning").forEach { service ->
            val jar = File(root, "$service/build/libs/service.jar")
            assertTrue(jar.isFile, "Missing standalone $service JAR")
            val mainClass = "urokplan.$service.${service.replaceFirstChar { it.uppercaseChar() }}ApplicationKt"
            JarFile(jar).use { archive ->
                assertEquals(mainClass, archive.manifest.mainAttributes.getValue("Main-Class"), service)
            }
            // Deliberately exclude Gradle's test runtime: missing SPI descriptors only fail in the fat JAR.
            URLClassLoader(arrayOf(jar.toURI().toURL()), ClassLoader.getPlatformClassLoader()).use { loader ->
                loader.loadClass(mainClass).getMethod("main", Array<String>::class.java)
                val registryType = loader.loadClass("io.grpc.NameResolverRegistry")
                val registry = registryType.getMethod("getDefaultRegistry").invoke(null)
                assertEquals("dns", registryType.getMethod("getDefaultScheme").invoke(registry), service)
                val builderType = loader.loadClass("io.grpc.ManagedChannelBuilder")
                val builder = builderType.getMethod("forTarget", String::class.java).invoke(null, "dns:///localhost:1")
                builderType.getMethod("usePlaintext").invoke(builder)
                val channel = builderType.getMethod("build").invoke(builder)
                val channelType = loader.loadClass("io.grpc.ManagedChannel")
                channelType.getMethod("shutdownNow").invoke(channel)
                channelType
                    .getMethod("awaitTermination", Long::class.javaPrimitiveType, TimeUnit::class.java)
                    .invoke(channel, 3L, TimeUnit.SECONDS)
            }
        }
    }
}
