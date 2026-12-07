package java.lang.management

/** En la web no hay tiempo de CPU por hilo (hay uno solo): el del reloj monótono. */
object ManagementFactory {
    fun getThreadMXBean(): HiloMX = HiloMX
}

object HiloMX {
    val currentThreadCpuTime: Long get() = java.lang.System.nanoTime()
}
