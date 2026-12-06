package androidx.room

/** Capa de compatibilidad (ordenador): `withTransaction` de room-ktx (solo Android), con la transacción de Room multiplataforma. */
suspend fun <R> RoomDatabase.withTransaction(bloque: suspend () -> R): R = useWriterConnection { it.immediateTransaction { bloque() } }
