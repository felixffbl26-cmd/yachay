package com.yachay.app.data

/**
 * Una clase de ejemplo ya transcrita (unos 20 minutos de Termodinámica), para probar los apuntes,
 * las tarjetas, el cuestionario y el chat sin tener que grabar una clase de verdad.
 * Está escrita como sale del reconocimiento de voz: oral, con muletillas y algún error.
 */
object SampleLecture {
    const val SUBJECT = "Física II (ejemplo)"
    const val TITLE = "Primera ley de la termodinámica"
    const val DURATION_MS = 21L * 60 * 1000

    val TRANSCRIPT =
        """
        [00:05] buenos días a todos hoy vamos a empezar con la primera ley de la termodinámica que es básicamente la conservación de la energía
        [00:21] antes de eso recuerden que la clase pasada vimos qué es un sistema un sistema es la parte del universo que estamos estudiando y todo lo demás es el entorno o los alrededores
        [00:40] hay tres tipos de sistemas el sistema abierto que intercambia masa y energía el sistema cerrado que solo intercambia energía y el sistema aislado que no intercambia ni masa ni energía
        [01:02] un ejemplo de sistema abierto es una olla hirviendo sin tapa sale vapor o sea sale masa y entra calor de la cocina
        [01:18] un sistema cerrado sería la misma olla pero con la tapa bien cerrada y un termo ideal sería un sistema aislado
        [01:35] ahora bien la energía interna que la vamos a llamar U es la suma de todas las energías de las moléculas del sistema la energía cinética de las moléculas y la energía potencial entre ellas
        [01:58] lo importante de la energía interna es que es una función de estado o sea solo depende del estado en que está el sistema no del camino que siguió para llegar ahí
        [02:16] en cambio el calor y el trabajo no son funciones de estado dependen del camino del proceso eso es muy importante y siempre lo pregunto en el examen
        [02:35] entonces la primera ley dice que el cambio de energía interna es igual al calor que entra al sistema menos el trabajo que hace el sistema
        [02:50] o sea delta U igual a Q menos W escríbanlo así delta U igual Q menos W
        [03:04] ojo con los signos que es donde todos se equivocan Q es positivo cuando el calor entra al sistema y negativo cuando sale
        [03:20] y W es positivo cuando el sistema hace trabajo sobre el entorno por ejemplo cuando el gas se expande y empuja el pistón
        [03:36] algunos libros de química usan la otra convención delta U igual Q más W donde W es el trabajo hecho sobre el sistema en este curso usamos la de física Q menos W
        [03:55] el trabajo de un gas que se expande es la integral de P dV o sea el área bajo la curva en el diagrama presión volumen
        [04:12] si la presión es constante el trabajo es simplemente P por delta V P por el cambio de volumen
        [04:28] por ejemplo un gas a 200 kilopascales que se expande de 0,01 a 0,03 metros cúbicos hace un trabajo de 200 mil por 0,02 que da 4000 joules
        [04:50] si además le dimos 10000 joules de calor entonces delta U es 10000 menos 4000 igual a 6000 joules la energía interna subió en 6000 joules
        [05:12] ahora veamos los procesos especiales son cuatro y los tienen que saber de memoria
        [05:24] primero el proceso isobárico a presión constante el trabajo es P delta V como acabamos de ver
        [05:40] segundo el proceso isocórico o isovolumétrico a volumen constante como el volumen no cambia el trabajo es cero entonces delta U es igual a Q todo el calor se va a energía interna
        [06:02] un ejemplo es calentar un gas en un recipiente rígido una lata cerrada la presión sube pero no hay trabajo
        [06:18] tercero el proceso isotérmico a temperatura constante para un gas ideal la energía interna solo depende de la temperatura entonces si T no cambia delta U es cero
        [06:40] y por lo tanto Q es igual a W todo el calor que entra sale como trabajo
        [06:54] el trabajo isotérmico es n R T por el logaritmo natural de V final sobre V inicial W igual n R T ln de V2 sobre V1
        [07:15] cuarto el proceso adiabático donde no hay intercambio de calor Q igual a cero
        [07:28] entonces delta U es igual a menos W si el gas se expande adiabáticamente hace trabajo y su energía interna baja o sea se enfría
        [07:46] por eso cuando sueltan el aire de una llanta el aire sale frío es una expansión casi adiabática
        [08:02] y en el adiabático se cumple que P por V a la gamma es constante donde gamma es el cociente de capacidades caloríficas Cp sobre Cv
        [08:20] para un gas monoatómico gamma es 5 tercios aproximadamente 1,67 y para el aire que es diatómico es 1,4
        [08:38] no se olviden que para el examen del lunes entra todo hasta los cuatro procesos especiales con sus fórmulas
        [08:52] y la práctica calificada es el miércoles de la próxima semana con problemas de primera ley y diagramas PV
        [09:10] bueno sigamos con los ciclos un ciclo es un proceso donde el sistema vuelve a su estado inicial
        [09:24] como la energía interna es función de estado en un ciclo completo delta U es cero entonces el calor neto es igual al trabajo neto
        [09:42] en el diagrama PV el trabajo neto del ciclo es el área encerrada por el ciclo si se recorre en sentido horario el trabajo es positivo es una máquina térmica
        [10:03] si se recorre en sentido antihorario el trabajo neto es negativo y eso es un refrigerador
        [10:18] una máquina térmica toma calor QH de una fuente caliente hace un trabajo W y bota calor QC a una fuente fría
        [10:36] la eficiencia de la máquina es lo que obtengo sobre lo que pago o sea el trabajo sobre el calor que entra eficiencia igual W sobre QH
        [10:55] y como W es QH menos QC la eficiencia también es 1 menos QC sobre QH
        [11:10] ninguna máquina puede tener eficiencia de 100 por ciento eso ya es la segunda ley que veremos la próxima clase
        [11:26] por ejemplo un motor de auto tiene una eficiencia de más o menos 25 a 30 por ciento la mayor parte de la energía de la gasolina se pierde como calor
        [11:45] la máquina ideal es la máquina de Carnot que trabaja entre dos temperaturas y su eficiencia es 1 menos TC sobre TH con las temperaturas en kelvin
        [12:05] ojo las temperaturas siempre en kelvin si ponen grados celsius el resultado sale mal y en el examen eso es cero
        [12:20] por ejemplo una máquina de Carnot entre 500 kelvin y 300 kelvin tiene eficiencia 1 menos 300 sobre 500 o sea 0,4 el 40 por ciento
        [12:42] ninguna máquina real que trabaje entre esas temperaturas puede superar ese 40 por ciento
        [12:58] ahora hablemos un poco de la capacidad calorífica la capacidad calorífica es cuánto calor necesito para subir un grado la temperatura
        [13:15] para gases hay dos la capacidad a volumen constante Cv y a presión constante Cp
        [13:30] Cp siempre es mayor que Cv porque a presión constante parte del calor se va en trabajo de expansión
        [13:45] para un gas ideal se cumple la relación de Mayer Cp menos Cv igual a R por mol donde R es 8,314 joules por mol kelvin
        [14:05] para un gas ideal monoatómico Cv es 3 medios de R y Cp es 5 medios de R
        [14:20] y la energía interna de un gas ideal es n por Cv por T entonces delta U es n Cv delta T sin importar el proceso
        [14:38] eso es muy útil porque así calculan delta U en cualquier proceso solo con el cambio de temperatura
        [14:55] veamos un ejemplo completo dos moles de gas monoatómico se calientan a volumen constante de 300 a 400 kelvin
        [15:12] delta U es 2 por 3 medios por 8,314 por 100 eso da unos 2494 joules
        [15:30] como es a volumen constante W es cero y Q es igual a delta U o sea 2494 joules
        [15:46] si el mismo calentamiento fuera a presión constante Q sería n Cp delta T 2 por 5 medios por 8,314 por 100 unos 4157 joules
        [16:06] y el trabajo sería la diferencia 4157 menos 2494 unos 1663 joules que también es n R delta T
        [16:25] alguna pregunta hasta aquí
        [16:31] sí profe en el isotérmico por qué el delta U es cero si entra calor
        [16:40] buena pregunta porque todo el calor que entra se usa para hacer trabajo la temperatura no sube y en un gas ideal U depende solo de T entonces U no cambia
        [17:02] imagínense un pistón que se va moviendo despacito mientras recibe calor el gas empuja y gasta toda esa energía empujando
        [17:20] bueno para la casa les dejo de tarea los problemas 5 al 12 del capítulo 19 del Serway entréguenlo el viernes por el aula virtual
        [17:38] y lean la sección de la segunda ley para la próxima clase porque vamos a empezar con entropía
        [17:52] resumiendo lo de hoy primera ley delta U igual Q menos W cuidado con los signos
        [18:06] los cuatro procesos isobárico isocórico isotérmico y adiabático cada uno con lo que se hace cero
        [18:20] en el isocórico W es cero en el isotérmico delta U es cero en el adiabático Q es cero
        [18:35] y en los ciclos delta U es cero y la eficiencia es W sobre QH con el límite de Carnot 1 menos TC sobre TH
        [18:52] importante los diagramas PV saber leer el área como trabajo eso viene seguro en la práctica
        [19:08] otra cosa que me preguntan mucho la diferencia entre calor y temperatura la temperatura mide la agitación de las moléculas el calor es energía en tránsito por una diferencia de temperatura
        [19:30] un cuerpo no tiene calor tiene energía interna el calor solo existe mientras pasa de un cuerpo a otro
        [19:46] y el equilibrio térmico es cuando dos cuerpos en contacto llegan a la misma temperatura y ya no pasa calor eso es la ley cero
        [20:05] bien eso es todo por hoy no se olviden de la tarea para el viernes y nos vemos el lunes en el examen estudien los cuatro procesos
        [20:20] cualquier duda me escriben al correo del curso que está en el sílabo hasta luego
        """.trimIndent()
}
