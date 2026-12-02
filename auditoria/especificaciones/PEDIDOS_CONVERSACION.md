# Pedidos hechos en la conversación

> Fuente: los mensajes que escribiste en la conversación de Claude Code en la que se construyó la app (2026-11-05 a 2026-11-28), en orden y numerados. Las citas «msj. N» del borrador remiten a esta lista. Las respuestas a las preguntas de opciones y el contenido de los ficheros que me indicaste (`~/Documentos/correcciones.txt`, `~/Documentos/modulos_nuevos.txt`) se recogieron en `PLAN.md`; de `correcciones.txt` solo se conserva la última versión (la del msj. 244).

### msj. 1 · 2026-11-05T11:40
Vamos a construir la app descrita en @SPEC.md siguiendo las normas de @CLAUDE.md.
Todavía no escribas código. Quiero un plan de implementación por fases, guardado en PLAN.md,
donde cada fase:
- se pueda completar en una o dos sesiones,
- termine con una APK de depuración que compila y se puede probar en el móvil,
- liste los archivos que se crearán o modificarán,
- incluya las pruebas automáticas y los casos de referencia que demostrarán que funciona.
Orden sugerido (ajústalo si ves dependencias):
0 esqueleto, puente nativo, Workers y pruebas; 1 motor de expresiones y complejos;
2 calculadora, teclado, variables, funciones, salidas reutilizables y proyectos;
3 raíces; 4 derivadas e integrales 1D; 5 gráficos 2D y explorador;
6 matrices y valores propios; 7 sistemas lineales, dispersos y no lineales;
8 optimización; 9 interpolación y ajuste; 10 EDO; 11 problemas de contorno;
12 integrales múltiples y 3D; 13 cuaderno, comparación, conversor, CSV y PDF;
14 modo docente y prácticas; 15 niveles de uso, pulido y APK firmada.
Define primero el formato común de resultados y la interfaz de los Workers, porque todos los
módulos dependen de ellos. Antes de cerrar el plan, hazme las preguntas que necesites sobre
ambigüedades de SPEC.md y señala los riesgos técnicos.

### msj. 2 · 2026-11-05T11:56
haz el commit y empieza la fase 0

### msj. 3 · 2026-11-05T12:36
adb -s BQNNJF5PBIHQCY4L install -r app/build/outputs/apk/debug/app-debug.apk

### msj. 4 · 2026-11-05T12:36
adb -s BQNNJF5PBIHQCY4L install -r app/build/outputs/apk/debug/app-debug.apk

### msj. 5 · 2026-11-05T12:37
adb -s BQNNJF5PBIHQCY4L install -r app/build/outputs/apk/debug/app-debug.apk

### msj. 6 · 2026-11-05T12:42
Sumar 10^9 terminos ha tardado 76 segundos. El resto funciona perfectamente.

### msj. 7 · 2026-11-05T12:43
sí, instálala

### msj. 8 · 2026-11-05T12:45
Ha tardado 3.54 la primera vez, 3.52 la segunda, 3.10 la tercera, 3.12 la cuarta.

### msj. 9 · 2026-11-05T12:46
haz el commit de la fase 0.

### msj. 10 · 2026-11-05T12:46
empieza la fase 1A

### msj. 11 · 2026-11-05T13:26
haz el commit de la fase 1A

### msj. 12 · 2026-11-05T13:27
instala la apk medicion en el movil

### msj. 13 · 2026-11-05T13:33
Todo ha ido bien en el movil.

### msj. 14 · 2026-11-05T13:33
empieza la fase 1B

### msj. 15 · 2026-11-05T18:04
instala la apk medicion en el movil

### msj. 16 · 2026-11-05T18:08
haz el commit de la fase 1B

### msj. 17 · 2026-11-05T18:09
empieza la fase 2A

### msj. 18 · 2026-11-05T18:33
instala la apk medicion en el movil

### msj. 19 · 2026-11-05T18:45
Todas las pruebas que me indicas funcionan bien, menos la de rotar el movil. Si lo roto, en la pantalla me sale el simbolo de rotación, le doy y la pantalla rota, pero después, al volver a rotarlo, este simbolo no sale y no puedo volver a rotarlo, a menos que active la rotación automática. La rotación automatica funciona bien. En el teclado numerico debe aparecer una e, para poder introducir el numero e, la letra e para introducir las constantes e1, e2, ... y la e de la notación científica, como en 1e-1, que es 0.1 No me gusta la linea con las salidas e. No debe aparecer en la version final del teclado. Tampoco me gusta la linea desplazable con las diferentes opciones Tric, Hiperb, ... Todas esas opciones deben ser visibles a la vez, colocandolas en dos lineas. Tampoco me gusta el modo en el que aparecen las salidas. Espero que sea algo que aparezca tan solo mientras estamos desarrollando la calculadora. Debe haber dos modos de calculo, uno en el que se introduzca la expresióń y cuando se ejecute, salga el resultado, desapareciendo la expresión, para podere introducir una nueva, y otro modo en el que salgan cada expresión introducida y debajo la salida como e1 = ... Cuando se cambie de un modo simple al del historial, la ultima salida del modo simple aparecera en pantalla como el siguiente e no definido = a la ultima salida del modo normal y cuando se pase del modo historial al normal aparecera como salida, sin e, la ultima salida del modo historial. Si tienes alguna duda sobre esto, me preguntarás.

### msj. 20 · 2026-11-05T18:48

### msj. 21 · 2026-11-05T18:48
7 filas y 6 columnas. Reduce el tamaño de las teclas para ello.

### msj. 22 · 2026-11-05T19:14
instala la apk

### msj. 23 · 2026-11-05T19:19
Las salidas en el modo historial deben tener un tamaño de letra menor, para que quepa más información en pantalla. Las salidas tienen que tener el mismo tamaño de letra que las expresiones en dicha pantalla. El resto está bien.

### msj. 24 · 2026-11-05T19:19
haz el commit de la fase 2A

### msj. 25 · 2026-11-05T19:23
empieza la fase 2B

### msj. 26 · 2026-11-05T19:53
instala la aplicacion

### msj. 27 · 2026-11-05T19:58
haz el commit de la fase 2B

### msj. 28 · 2026-11-05T19:58
empieza la fase 2C

### msj. 29 · 2026-11-05T20:32
instala la apk

### msj. 30 · 2026-11-05T20:55
haz el commit de la fase 2C

### msj. 31 · 2026-11-05T20:55
empieza la fase 3A

### msj. 32 · 2026-11-05T21:41
instala la apk

### msj. 33 · 2026-11-05T21:44
Al calcular la solucion del ejemplo o con tan(x), no da ningún resultado. Una pantalla Solo con el titulo y nada mas.

### msj. 34 · 2026-11-05T22:32
instala la apk

### msj. 35 · 2026-11-05T22:36
haz el commit de la fase 3A

### msj. 36 · 2026-11-05T22:36
empieza la fase 3B

### msj. 37 · 2026-11-05T23:26
instala la apk

### msj. 38 · 2026-11-05T23:33
haz el commit de la fase 3B

### msj. 39 · 2026-11-05T23:33
empieza la fase 4A

### msj. 40 · 2026-11-06T09:40
instala la apk

### msj. 41 · 2026-11-06T09:44
haz el commit de la fase 4A

### msj. 42 · 2026-11-06T09:44
empieza la fase 4B

### msj. 43 · 2026-11-06T10:14
que estas hacciendo ahora?

### msj. 44 · 2026-11-06T10:27
instala la apk

### msj. 45 · 2026-11-06T10:31
haz el commit de la fase 4B

### msj. 46 · 2026-11-06T10:33
Si no te digo nada sobre una fase, todo va bien.

### msj. 47 · 2026-11-06T10:33
empieza la fase 4C

### msj. 48 · 2026-11-06T11:35
instala la apk

### msj. 49 · 2026-11-06T11:41
haz el commit de la fase 4C

### msj. 50 · 2026-11-06T11:42
empieza la fase 5A

### msj. 51 · 2026-11-06T13:44
instala la apk

### msj. 52 · 2026-11-06T13:50
Solo aparece el deslizador de b, no el de a. No aparece el deslizador en el ejemplo de graficacicon onda(x,a)

### msj. 53 · 2026-11-06T14:21
haz el commit de la fase 5A

### msj. 54 · 2026-11-06T14:21
empieza la fase 5B

### msj. 55 · 2026-11-06T15:53
instala la apk

### msj. 56 · 2026-11-06T15:56
haz el commit de la fase 5B

### msj. 57 · 2026-11-06T15:57
empieza la fase 6A

### msj. 58 · 2026-11-06T18:27
instala la apk

### msj. 59 · 2026-11-06T18:34
haz el commit de la fase 6A

### msj. 60 · 2026-11-06T18:35
empieza la fase 6B

### msj. 61 · 2026-11-06T19:16
instala la apk

### msj. 62 · 2026-11-06T19:40
Hay un problema a la hora de introducir las funciones con el teclado nativo de android. A veces hay que pulsar varias veces una tecla para que aparezca el caracter correspondiente, a veces no. No he logrado identifiar el patron de cuantas veces hay que pulsar cada tecla.

### msj. 63 · 2026-11-06T20:01
cual es el estado de la verificacion?

### msj. 64 · 2026-11-06T20:18
haz el commit de la fase 6B

### msj. 65 · 2026-11-06T20:18
empieza la fase 6C

### msj. 66 · 2026-11-06T21:27
instala la apk

### msj. 67 · 2026-11-06T21:33
Al calcular los valores propios general de la matriz simetrica [[2,1],[1,2]] da 3+0i, 1+0i. El 0i no debería de aparecer.

### msj. 68 · 2026-11-06T21:35
haz el commit de la fase 6C

### msj. 69 · 2026-11-06T21:35
empieza la fase 7A

### msj. 70 · 2026-11-06T22:46
Prueba de nuevo. No hay ningñun problema con mi internet

### msj. 71 · 2026-11-06T22:50
continua donde lo dejaste

### msj. 72 · 2026-11-06T23:04
Cuanto tiempo queda de verificación?

### msj. 73 · 2026-11-06T23:07
Quiero que , a partir de ahora, siempre me des estimaciones del tiempo que van a tardar las distintas tareas que realices.

### msj. 74 · 2026-11-06T23:30
instala la apk

### msj. 75 · 2026-11-06T23:36
haz el commit de la fase 7A

### msj. 76 · 2026-11-06T23:36
empieza la fase 7B

### msj. 77 · 2026-11-07T05:57
instala la apk

### msj. 78 · 2026-11-07T06:03
haz el commit de la fase 7B

### msj. 79 · 2026-11-07T06:04
ahora?

### msj. 80 · 2026-11-07T06:04
empieza la fase 7C

### msj. 81 · 2026-11-07T09:05
instala la apk

### msj. 82 · 2026-11-07T09:09
haz el commit de la fase 7C

### msj. 83 · 2026-11-07T09:09
empieza la fase 8A

### msj. 84 · 2026-11-08T17:12
instala la apk

### msj. 85 · 2026-11-08T17:17
haz el commit de la fase 8A

### msj. 86 · 2026-11-08T17:18
Que modelo se esta usando y cuales estan disponibles?

### msj. 87 · 2026-11-08T17:19
que nivel estoy usando y cuales estan disponibles?

### msj. 88 · 2026-11-08T17:24
empieza la fase 8B

### msj. 89 · 2026-11-08T18:54
instala la apk

### msj. 90 · 2026-11-08T18:58
Todo bien. que haces despues?

### msj. 91 · 2026-11-08T18:58
haz el commit de la fase 8B

### msj. 92 · 2026-11-08T18:59
empieza la fase 8C

### msj. 93 · 2026-11-08T19:59
instala la apk

### msj. 94 · 2026-11-08T20:09
haz el commit de la fase

### msj. 95 · 2026-11-08T20:09
empieza la fase 9A

### msj. 96 · 2026-11-08T21:44
instala la apk

### msj. 97 · 2026-11-08T21:48
que es lo proximo?

### msj. 98 · 2026-11-08T21:49
el commit

### msj. 99 · 2026-11-08T21:49
fase 9B

### msj. 100 · 2026-11-08T23:05
instala la apk

### msj. 101 · 2026-11-08T23:09
commit

### msj. 102 · 2026-11-08T23:09
proxima etapa

### msj. 103 · 2026-11-09T00:30
instala la apk

### msj. 104 · 2026-11-09T00:34
commit

### msj. 105 · 2026-11-09T00:35
siguiente etapa

### msj. 106 · 2026-11-09T07:48
instala la apk

### msj. 107 · 2026-11-09T07:55
commit

### msj. 108 · 2026-11-09T07:56
siguiente etapa

### msj. 109 · 2026-11-09T10:42
instala la apk

### msj. 110 · 2026-11-09T10:45
commit

### msj. 111 · 2026-11-09T10:45
siguiente etapa

### msj. 112 · 2026-11-09T12:51
instala la apk

### msj. 113 · 2026-11-09T12:55
commit

### msj. 114 · 2026-11-10T11:02
continua con la siguiente etapa

### msj. 115 · 2026-11-10T22:42
instala la apk

### msj. 116 · 2026-11-10T22:55
instala la apk

### msj. 117 · 2026-11-10T23:01
commit

### msj. 118 · 2026-11-10T23:02
siguiente etapa

### msj. 119 · 2026-11-11T00:27
instala la apk

### msj. 120 · 2026-11-11T00:32
commit

### msj. 121 · 2026-11-11T00:33
siguiente etapa

### msj. 122 · 2026-11-11T06:35
instala la apk

### msj. 123 · 2026-11-11T06:38
commit

### msj. 124 · 2026-11-11T06:38
siguiente etapa

### msj. 125 · 2026-11-11T09:24
instala la apk

### msj. 126 · 2026-11-11T09:29
commit

### msj. 127 · 2026-11-11T09:29
siguiente etapa

### msj. 128 · 2026-11-11T10:45
instala la apk

### msj. 129 · 2026-11-11T10:50
Hay subindices que no aparecen. Esto ya paso en algun otro caso pero no te lo dije. Por ejemplo, en RK4, en el modo docente, en la fórmula no aparecen todos los subindices. En Gauss-Seidel no aparecen tampoco algunos de los subindices y superindices. Aparecen rectangulos donde tendrían que estar os caracteres. Lo mismo en BFGS.

### msj. 130 · 2026-11-11T11:51
instala la apk

### msj. 131 · 2026-11-11T11:55
Todavia hay subindices que no aparecen. En la formula de RK4, el primer subindice de k, me imagino que correspondera a k_1, no aparece.

### msj. 132 · 2026-11-11T13:37
instala la apk

### msj. 133 · 2026-11-11T13:38
commit

### msj. 134 · 2026-11-11T13:38
siguiente etapa

### msj. 135 · 2026-11-11T16:49
instala la apk

### msj. 136 · 2026-11-11T16:54
commit

### msj. 137 · 2026-11-11T16:54
siguiente etapa

### msj. 138 · 2026-11-11T18:14
instala la apk

### msj. 139 · 2026-11-11T18:18
commit

### msj. 140 · 2026-11-11T18:18
siguiente etapa

### msj. 141 · 2026-11-11T19:52
cuanto le queda a la verificacion?

### msj. 142 · 2026-11-11T20:54
cuanto le queda a la verificacion?

### msj. 143 · 2026-11-11T21:18
cuanto le queda a la verificacion?

### msj. 144 · 2026-11-11T23:33
keytool -genkeypair -v -keystore calculadora-numerica.jks -alias calculadora -keyalg RSA -keysize 4096 -validity 36500

### msj. 145 · 2026-11-11T23:36
Quiero hacer correcciones en la app. Tengo un texto donde están las correcciones. Pero no puedo pegar el texto aquí, no se porque. Como lo pego?

### msj. 146 · 2026-11-11T23:38
las correcciones están en ~/Documentos/correcciones.txt

### msj. 147 · 2026-11-12T06:48
instala la apk

### msj. 148 · 2026-11-12T06:53
commit

### msj. 149 · 2026-11-12T06:53
siguiente etapa

### msj. 150 · 2026-11-12T08:38
instala la apk

### msj. 151 · 2026-11-12T08:46
commit

### msj. 152 · 2026-11-12T08:46
siguiente fase

### msj. 153 · 2026-11-12T13:37
instala la apk

### msj. 154 · 2026-11-12T13:40
commit

### msj. 155 · 2026-11-12T13:41
siguiente etapa

### msj. 156 · 2026-11-12T16:31
instala la apk

### msj. 157 · 2026-11-12T16:35
commit

### msj. 158 · 2026-11-12T16:35
cuales son las sugerencias ded que más añadir?

### msj. 159 · 2026-11-12T16:37
aparte ded estas sugerencias, dame algunas más

### msj. 160 · 2026-11-12T16:40
implementa 2,3,7,8,9,10,15,1,4,11

### msj. 161 · 2026-11-12T18:51
instala la apk

### msj. 162 · 2026-11-12T18:54
commit

### msj. 163 · 2026-11-12T18:54
siguiente etapa

### msj. 164 · 2026-11-12T21:29
instala la apk

### msj. 165 · 2026-11-12T21:53
commit

### msj. 166 · 2026-11-12T21:54
siguiente paso

### msj. 167 · 2026-11-12T23:55
nstala la apk

### msj. 168 · 2026-11-12T23:59
commit

### msj. 169 · 2026-11-13T00:00
siguiente etapa

### msj. 170 · 2026-11-13T08:31
instala la apk

### msj. 171 · 2026-11-13T08:40
sin(x)/x en 0 daq 0.017453. Al intentar usar el modulo grafica y escribir la función con el teclado android no puedo hacerlo. Sale el teclado y se cierra inmediatamente.

### msj. 172 · 2026-11-13T10:02
instala la apk

### msj. 173 · 2026-11-13T10:03
commit

### msj. 174 · 2026-11-13T10:04
siguiente fase

### msj. 175 · 2026-11-13T11:33
instala la apk

### msj. 176 · 2026-11-13T11:36
commit

### msj. 177 · 2026-11-13T11:37
siguiente etapa

### msj. 178 · 2026-11-13T15:26
instala la apk

### msj. 179 · 2026-11-13T15:28
commit

### msj. 180 · 2026-11-13T15:29
siguiente etapa

### msj. 181 · 2026-11-13T17:19
instala la apk

### msj. 182 · 2026-11-13T17:21
commit

### msj. 183 · 2026-11-13T17:22
siguiente etapa

### msj. 184 · 2026-11-13T22:13
instala la apk

### msj. 185 · 2026-11-13T22:16
commit

### msj. 186 · 2026-11-13T22:16
No se va a implementar las etapas 17I y 17J. Eliminalas.

### msj. 187 · 2026-11-13T22:18
en $HHOME/Documentos/correcciones.txt tengo correcciones a hacer a la app.

### msj. 188 · 2026-11-13T22:23
Añade 1,3 y 4 a la fase 19. Cuales otras nuevas sugeririas?

### msj. 189 · 2026-11-13T22:25
añade 1,2,3,4,5,6 a la fase 19. Cuales otras nuevas sugeririas?

### msj. 190 · 2026-11-13T22:28
Añade 1,3 y 5. Cualesw otras nuevas añadirias?

### msj. 191 · 2026-11-13T22:30
añade 7.

### msj. 192 · 2026-11-13T22:30
siguiente etapa

### msj. 193 · 2026-11-14T05:30
instala la apk

### msj. 194 · 2026-11-14T05:33
Funciona todo bien, pero en las funciones no es necesario tener funciones duplicadas entre el teclado ordinario y el alternativo. Incorpora esto en la proxima etapa. Haz el commit de la actual.

### msj. 195 · 2026-11-14T05:37
Ajusta tambien el la proxima etapa que el tamaño de los simbolos y funciones que muestran cual es la función o simbolo alternativo es pequeño. En los ajustes se deben ofrecer tres tamaños, el actual y dos mayores. Se fijara por defecto el intermedio.

### msj. 196 · 2026-11-14T05:38
siguiente etapa

### msj. 197 · 2026-11-14T10:20
instala la apk

### msj. 198 · 2026-11-14T10:25
Debes añadir en el teclado (especialmente en las EDO, problemas de contorno y cualquier sitio donde se pueda escribir una derivada, el signo prima (para la y') para la derivada. Esto lo dejas para la siguiente etapa. Haz el commit y haz la siguiente etapa.

### msj. 199 · 2026-11-14T13:26
instala la apk

### msj. 200 · 2026-11-14T13:31
commit

### msj. 201 · 2026-11-14T13:33
en vez de seguir con la fase 19, vas a añadir una etapa 18D. Su contenido está en el fichero $HOME/Documentos/correcciones.txt

### msj. 202 · 2026-11-14T18:21
instala la apk

### msj. 203 · 2026-11-14T18:26
commit

### msj. 204 · 2026-11-14T18:26
siguiente etapa

### msj. 205 · 2026-11-14T23:21
instala la apk

### msj. 206 · 2026-11-14T23:29
commit

### msj. 207 · 2026-11-14T23:33
cuando se habre un teclado (de calculadora o ABC, cualquier tecla),para escribir una función o un numero o una matriz o lo que sea, al darle al boton del sistema de vuelta atras (de los tres botones que salen abajo del sistema, está el cuadrado a la izquierda, que saca las aplicaciones que has abierto y estan funcionando, el circulo que sale en el centro, que saca el menu de aplicaciones, y una flecha apuntando a la izquierda, que va hacia atras, pues me refiero a esa flechha) se sale del modulo que se tiene abierto. Tiene que cerrar el teclado, no el modulo. Añade esto a la siguiente etapa y haz la siguiente etapa, que es la 19B.

### msj. 208 · 2026-11-15T05:03
instala la apk

### msj. 209 · 2026-11-15T05:10
commit

### msj. 210 · 2026-11-15T05:10
siguiente etapa

### msj. 211 · 2026-11-15T08:54
instala la apk

### msj. 212 · 2026-11-15T08:57
commit

### msj. 213 · 2026-11-15T08:57
siguiente etapa

### msj. 214 · 2026-11-15T11:19
instala la apk

### msj. 215 · 2026-11-15T11:27
commit

### msj. 216 · 2026-11-15T11:27
siguiente etapa

### msj. 217 · 2026-11-15T13:18
instala la apk

### msj. 218 · 2026-11-15T13:19
instala la apk

### msj. 219 · 2026-11-15T13:25
commit

### msj. 220 · 2026-11-15T13:25
siguiente etapa

### msj. 221 · 2026-11-15T17:47
instala la apk

### msj. 222 · 2026-11-15T17:53
commit

### msj. 223 · 2026-11-15T17:53
siguiente etapa

### msj. 224 · 2026-11-15T20:21
instala la apk

### msj. 225 · 2026-11-15T20:26
commit

### msj. 226 · 2026-11-15T20:29
Siguiente etapa

### msj. 227 · 2026-11-15T22:58
instala la apk

### msj. 228 · 2026-11-15T23:03
commit

### msj. 229 · 2026-11-15T23:04
Siguiente etapa

### msj. 230 · 2026-11-16T04:21
instala la apk

### msj. 231 · 2026-11-16T04:27
commit

### msj. 232 · 2026-11-16T04:27
Siguiente etapa

### msj. 233 · 2026-11-16T09:22
instala la apk

### msj. 234 · 2026-11-16T09:27
commit

### msj. 235 · 2026-11-16T09:30
Siguiente etapa

### msj. 236 · 2026-11-16T11:30
instala la apk

### msj. 237 · 2026-11-16T11:34
commit

### msj. 238 · 2026-11-16T11:34
Siguiente etapa

### msj. 239 · 2026-11-16T15:10
instala la apk

### msj. 240 · 2026-11-16T15:15
commit

### msj. 241 · 2026-11-16T15:15
Siguiente etapa

### msj. 242 · 2026-11-16T17:43
instala la apk

### msj. 243 · 2026-11-16T17:47
commit

### msj. 244 · 2026-11-16T17:48
Quiero que incorpores las correciones del fichero $HOME/Docuemtos/correcciones.txt

### msj. 245 · 2026-11-16T19:58
que estas haciendo? Cuanto queda?

### msj. 246 · 2026-11-16T20:06
instala la apk

### msj. 247 · 2026-11-16T20:11
commit

### msj. 248 · 2026-11-16T20:13
Quiero que incorpores las mejoras propuestas en el fichero $HOME/Documentos/modulos_nuevos.txt

### msj. 249 · 2026-11-16T20:19
adelante

### msj. 250 · 2026-11-17T07:03
cuando termines la 21D para para instalar la apk en el movil y decidir si se hace commit o se modifica algo de lo hecho hasts ahora. Me darás las cosas a probar en el movil de cada sección hecha. Cuanto le queda a la sección 21D?

### msj. 251 · 2026-11-17T14:52
continua donde lo dejaste antes de la interrupción

### msj. 252 · 2026-11-17T18:57
dame las decisiones a validar.

### msj. 253 · 2026-11-17T18:57
instala la apk

### msj. 254 · 2026-11-17T18:58
Me has dado lo que hay que vlaidar, pero no me dices las pruebas concretas, como me has dicho siempre hasta este momento.

### msj. 255 · 2026-11-17T19:01
commit

### msj. 256 · 2026-11-17T19:31
En el teclado de la calculadora y en el ABC tienen que ponerse los simbolos de mayor y menor. En "Todas f(x)", los botones de selección ocupan demasiado de la pantalla y apenas dejan sitio para ver las funciones. También el texto de ese boton casi se sale del boton, de hecho, el parentesis toca el lado derecho del boton.El boton de borrado del teclado de la calculadora, en cualquiera de sus versiones, solo borra una vez cuando se mantiene pulsado. Debe seguir borrarndo mientras se pulse. Pero eso debe ocurrir solo con esa tecla. El resto de teclas, si de mantienen pulsadas, solo deben generar una pulsación. La fraccion continua de 355//113 da [3;7,16], pero la de 355/113 con el simbolo de división que aparece en el teclado ABC  da [3; 7, 16, 355846999634,7] o algo similar. Eso revela que los simbolos de división del teclado de android y el del teclado ABC no funcionan igual. Deben funcionar igual los 2 y el comportamiento debe ser el del teclado de android, que da el resultado que dijiste. Eso hay que corregirlo. Sigue tambien con las 4 etapas siguientes. Cuando termines las correcciones y las 4 etapas, me darás las lista de pruebas a hacer en el movil y me dirás que estás listo para instalar la apk.

### msj. 257 · 2026-11-18T06:44
instala la apk

### msj. 258 · 2026-11-18T06:54
commit

### msj. 259 · 2026-11-18T06:56
Cuantas etapas quedan y cuales eran las siguientes? fases?

### msj. 260 · 2026-11-18T06:57
sigue con la 21J, 21K y 21L y con la fase 22 completa.

### msj. 261 · 2026-11-19T02:53
instala la apk

### msj. 262 · 2026-11-19T03:01
commit

### msj. 263 · 2026-11-19T03:01
Cuantas etapas quedan y cuales son las siguientes?

### msj. 264 · 2026-11-19T03:02
sigue con la fase 23 completa

### msj. 265 · 2026-11-19T08:01
instala la apk

### msj. 266 · 2026-11-19T08:15
commit

### msj. 267 · 2026-11-19T08:16
sigue con la fase 24 completa

### msj. 268 · 2026-11-19T18:11
instala la apk

### msj. 269 · 2026-11-19T18:28
Haz la tanda completa de los emuladores. Si todo sale bien, has el commit de esta fase y haz siguiente fase, la 25, incluyendo su tanda de emuladores correspondientes.

### msj. 270 · 2026-11-20T07:37
instala la apk

### msj. 271 · 2026-11-20T07:50
haz el commit

### msj. 272 · 2026-11-20T07:53
Fase 27. La 26 la dejamos para mas tarde. Si hay algo de la 26 que es necesario para la 27, implementalo también.

### msj. 273 · 2026-11-20T15:01
instala en el movil

### msj. 274 · 2026-11-25T09:20
continua donde paraste

### msj. 275 · 2026-11-25T15:05
instala la apk

### msj. 276 · 2026-11-25T15:12
Todo correcto. Haz el commit de la fase 27 y despues el de la 28. Despues quiero que me muestres los pasos de la 26.

### msj. 277 · 2026-11-25T15:28
Quiero que desarolles 26B, 26D, 26E, 26G, 26H, 26J, 26N y 26P. El resto quiero que las almacenes, pues no las voy a implementar a corto plazo.

### msj. 278 · 2026-11-25T19:08
en que punto estamos?

### msj. 279 · 2026-11-25T20:22
haz el commit

### msj. 280 · 2026-11-25T20:28
Todo va perfectamente. Lo que hay que mejorar ahora es la usabilidad de la app. Proponme diferentes opciones y posibilidades para aumentar la usabilidad. Una de las cosas que tienes que hacer es ofrecer una ordenación alternativa de los modulos, basada en el campo al que perteneces, sin simple, intermedio, avanzado. En este tipo de ordenación  todos los modulos estarán en modo avanzado. El campo no será solo "matemáticas", "Fisica", Biología", sino que tiene que ser algo más especifico. También tienes que incrementar el numero de ejemplos en algunos modulos. Al comienzo, en los primeros modulos que se diseñaron, me proponías solo un ejemplo o dos, sin embargo, en los modulos finales, me propones más ejemplos. Tienes que aumentar el numero de ejemplo. También tienes que hacer que, sacando la misma información, los mismos resultados, no sea necesario desplazarse tanto por la pantalla, sino solo cuando sea necesario. Y también las salidas tienen que ser más atractivas a la vista. Ahora cuesta un poco seguir el flujo de la salida, por que es poco atractivo. El modulo de calculadora, que es por donde comenzó la app no se debe modificar significativamente, pues funciona bastante bien. Como mucho en color, en visual, pero su uso es muy bueno. Puedes proponer cambiar los colores generales de la app. Pero sobre todo me importa la usabilidad.

### msj. 281 · 2026-11-25T20:43
Sobre "1. Catalogo...". No debería haber campos con un solo modulo, salvo que veas que es la unica posibilidad. Propon otra distribución. Te diré entonces si acepto la nueva, la anterior (que es la que me has dado ahora), te pido una nueva o te propongo cambios. Pero la mayoría de los campos me parecen correctos. Sobre "2. Menos desplazamiento", correcto. Sobre  "3. Salidas mas ...". El veredicto no debe ser lo primero que salga. Primero debe ir el resultado y más adelante (tu decides donde) el veredicto. La propuesta de "Una frase..." me parece bien, pero sin que desaparezca la información que aparece ahora. Decidir en ajustes si aparece e-8 o la alternativa que propones. El resto correcto. Sobre "4. Más ejemplos". Todo bien. Sobre "5. Más colores". Correcto. Sobre "6. Otras mejoras...". Correcto. Un ejemplo rellena o calculo. Se decide en ajustes (rellena por defecto).

### msj. 282 · 2026-11-25T20:46
La distribución actual esta bien. La fila de arriba debe tener siempre la calculadora. Esta bien que aparezca en un modulo, pero debe estar siempre accesible. Escribe el plan y empieza con la primera etapa.

### msj. 283 · 2026-11-25T23:12
puedes instalar la apk ahora, con la 29A?

### msj. 284 · 2026-11-25T23:23
1. Los ejemplos, los "prueba con" no pueden aparecer en una linea unica, donde tenga que desplazar para ver el resto. Tampoco pueden estar al comienzo del modulo. La info de "f se anula en x=...." también tiene que aparecer en un recuadro de color. 2. No hay una forma evidente de volver a sacar el formulario de introducción de datos para volver a calcular. Tiene que ser más evidente que el lapiz. El boton de calcular debe ser más evidente. Debe ser más claro donde se tiene que pulsar para ejecutar el calculo. 3. OK. 4. Las graficas en carrusel deben estar por defecto, pero debe ser posible el comportamiento anterior en ajustes. 5. Ok. 6. En horizontal, la linea superior ocupa demasiado, debe ser mas pequeña, para que se vea más en la pantalla. Los dos paneles me parece bien. 7. Ok. 8. Paletas. Ok. Agrega alguna más. Exponentes. Ok. "Al tocar..." Ok. Despues de esto, ¿que debo hacer?

### msj. 285 · 2026-11-26T08:51
ya está conectado, instala la apk

### msj. 286 · 2026-11-26T08:55
haz el commit.

### msj. 287 · 2026-11-26T08:58
Los ejemplos deben estar todos compactados y desplegarse cuando se quiern ver y utilizar, en la misma posición que ahora. Al pasar a horizontal, se van los dos paneles, siendo el de la izquierda el formulario abierto para poder modificar datos. Al volver al modo vertical, no vuelve al estado anterior, ya fuera mostrar el formulario, ya fuera tenerlo compactado como despuñes de un calculo. Debe volver al estado anterior. Implementa esto y ademas haz las etapas 29B y 29C.

### msj. 288 · 2026-11-26T18:24
instala la apk

### msj. 289 · 2026-11-26T18:33
En modulos, toda la parte superior ocupa mucho. sta el buscar, el ordenar, la ayuda y ajustes, los recientes y entonces empiezan los modulos: Numeros... Matemática discreta, ... Pero esto empieza my abajo. Todo lo que hay por encima de los modulos debe ocupar menos, ser más compacto, para que la lista de modulos aparezca antes. No veo los favoritos ni como declarar un modulo como favorito. Haz el commit de las etapas que se han hecho y después corrige lo que te he dicho y haz las dos etapas siguientes.

### msj. 290 · 2026-11-26T22:15
cuanto le queda para que se pueda instalar la apk en el movil? Cuanto queda para que termine lo que está haciendo ahora?

### msj. 291 · 2026-11-26T22:16
instala la apk

### msj. 292 · 2026-11-26T23:21
Cuando termines, de hacer lo que estas haciendo, haz el commit de las fases que quedan.

### msj. 293 · 2026-11-27T15:58
Queda algo que hacer, algo pendiente en la app?

### msj. 294 · 2026-11-27T15:59
haz las fases aplazadas de la 26

### msj. 295 · 2026-11-28T00:01
Que pasos quedan pendientes de dar?

### msj. 296 · 2026-11-28T00:02
da los pasos pendientes

### msj. 297 · 2026-11-28T07:28
Continua

### msj. 298 · 2026-11-28T07:37
hhaz el commit

### msj. 299 · 2026-11-28T13:06
Haz lo que dice en el fichero $HOME/Documentos/calculadora-numerica/auditoria.txt

