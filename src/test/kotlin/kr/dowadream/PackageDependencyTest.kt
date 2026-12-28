package kr.dowadream

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 기능 패키지끼리 서로를 부르지(순환) 않는지. import 줄만 읽어서 확인한다. */
class PackageDependencyTest {
    private val root = File("src/main/kotlin/kr/dowadream")
    private val importLine = Regex("""^import kr\.dowadream\.([a-z]+)\.""", RegexOption.MULTILINE)

    /** 패키지 → 그 패키지가 부르는 다른 패키지들 */
    private val uses: Map<String, Set<String>> = root.listFiles { f -> f.isDirectory }!!.associate { dir ->
        val called = dir.walk().filter { it.extension == "kt" }
            .flatMap { importLine.findAll(it.readText()).map { m -> m.groupValues[1] } }.toSet()
        dir.name to called - dir.name
    }

    @Test
    fun `기능 패키지는 서로 돌아가며 부르지 않는다`() {
        assertTrue(uses.size > 5, "소스 폴더를 읽지 못했어요: ${root.absolutePath}")
        // 남은 패키지를 부르지 않는 것부터 지워 나가면, 순환에 걸린 것만 남는다
        val left = uses.toMutableMap()
        while (true) {
            val free = left.filterValues { called -> called.none { it in left } }.keys
            if (free.isEmpty()) break
            left -= free
        }
        assertEquals(emptyMap(), left.mapValues { (_, called) -> called.filter { it in left } })
    }
}
