package java.util.concurrent

/** Capa de compatibilidad (web): un solo hilo, un mapa normal (en el orden de inserción). */
typealias ConcurrentHashMap<K, V> = LinkedHashMap<K, V>
