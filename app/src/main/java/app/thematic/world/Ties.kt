package app.thematic.world

/** Bonds by member, from the town's story bible. */
object Ties {
    private val byMember: Map<String, List<Bond>> by lazy {
        val m = HashMap<String, MutableList<Bond>>()
        for (b in Bible.bonds) { m.getOrPut(b.a) { ArrayList() }.add(b); m.getOrPut(b.b) { ArrayList() }.add(b) }
        m
    }
    private val pairs: Map<String, Bond> by lazy { Bible.bonds.associateBy { key(it.a, it.b) } }
    fun key(a: String, b: String) = if (a < b) "$a|$b" else "$b|$a"
    fun of(id: String): List<Bond> = byMember[id].orEmpty()
    fun between(a: String, b: String): Bond? = pairs[key(a, b)]
    fun otherOf(b: Bond, id: String) = if (b.a == id) b.b else b.a
    /** How this tie reads from [id]'s side ("Looks up to" / "Looked up to by"). */
    fun label(b: Bond, id: String): String = if (b.tie == Tie.MENTOR && b.b == id) "Looked up to by" else b.tie.label
    fun bio(id: String): Bio? = Bible.bios[id]
}
