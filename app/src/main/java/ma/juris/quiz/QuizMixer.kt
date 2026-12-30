package ma.juris.quiz

import java.util.Random

/** يرتب الدفعة بحيث لا يتتالى سؤالان من النوع نفسه ما دام ذلك ممكناً. */
fun mixKinds(batch: List<QuizQuestion>, previous: QuizKind? = null, r: Random = Random()): List<QuizQuestion> {
    val groups = batch.shuffled(r).groupBy { it.kind }.mapValues { ArrayDeque(it.value) }.toMutableMap()
    val out = ArrayList<QuizQuestion>(batch.size)
    var last = previous
    while (groups.isNotEmpty()) {
        val left = batch.size - out.size
        val allowed = groups.keys.filter { it != last }.ifEmpty { groups.keys.toList() }
        // النوع الذي صار يمثل أكثر من نصف الباقي يُقدَّم حتى لا يتكدس في الآخر
        var kind = allowed.firstOrNull { groups.getValue(it).size * 2 > left }
        if (kind == null) {
            var x = r.nextInt(allowed.sumOf { groups.getValue(it).size })
            kind = allowed.first { x -= groups.getValue(it).size; x < 0 }
        }
        val queue = groups.getValue(kind)
        out.add(queue.removeFirst())
        if (queue.isEmpty()) groups.remove(kind)
        last = kind
    }
    return out
}
