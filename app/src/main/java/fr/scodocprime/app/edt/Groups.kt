package fr.scodocprime.app.edt

import org.json.JSONArray
import org.json.JSONObject

/** « promo|nom » : les noms se répètent d'une promo à l'autre (INFO), donc la promo fait partie de la clé. */
typealias GroupKey = String

fun groupKey(promo: String, name: String): GroupKey = "$promo|$name"

data class GroupNode(
    val key: GroupKey,
    val promo: String,
    val promoLabel: String,
    val name: String,
    val parent: GroupKey?,
    val children: List<GroupKey>,
    val depth: Int,
)

data class TransversalGroup(val key: GroupKey, val promo: String, val name: String, val conflicts: List<GroupKey>)

data class Promo(val promo: String, val label: String, val root: GroupKey)

data class GroupIndex(val promos: List<Promo>, val nodes: Map<GroupKey, GroupNode>, val transversal: List<TransversalGroup>)

private fun JSONObject.optStr(k: String): String? = if (isNull(k)) null else optString(k).takeIf { has(k) }

fun buildGroupIndex(treeJson: String, transversalJson: String?): GroupIndex {
    val nodes = LinkedHashMap<GroupKey, GroupNode>()
    val promos = mutableListOf<Promo>()

    fun visit(raw: JSONObject, promo: String, label: String, parent: GroupKey?, depth: Int): GroupKey {
        val key = groupKey(promo, raw.getString("name"))
        val kids = mutableListOf<GroupKey>()
        nodes[key] = GroupNode(key, promo, label, raw.getString("name"), parent, kids, depth)
        val children = raw.optJSONArray("children") ?: JSONArray()
        for (i in 0 until children.length()) kids += visit(children.getJSONObject(i), promo, label, key, depth + 1)
        return key
    }

    val tree = JSONArray(treeJson)
    for (i in 0 until tree.length()) {
        val root = tree.getJSONObject(i)
        val promo = root.optStr("promo") ?: root.getString("name")
        val label = root.optStr("promotxt") ?: root.optStr("buttxt") ?: promo
        promos += Promo(promo, label, visit(root, promo, label, null, 0))
    }

    val transversal = mutableListOf<TransversalGroup>()
    if (transversalJson != null) {
        val arr = JSONArray(transversalJson)
        for (i in 0 until arr.length()) {
            val t = arr.getJSONObject(i)
            val promo = t.getString("train_prog")
            val conf = t.optJSONArray("conflicting_groups") ?: JSONArray()
            transversal += TransversalGroup(
                groupKey(promo, t.getString("name")), promo, t.getString("name"),
                (0 until conf.length()).map { groupKey(promo, conf.getJSONObject(it).getString("name")) },
            )
        }
    }
    return GroupIndex(promos, nodes, transversal)
}

fun ancestorsOf(index: GroupIndex, key: GroupKey): List<GroupKey> {
    val out = mutableListOf<GroupKey>()
    var cur: GroupKey? = key
    while (cur != null && cur in index.nodes) {
        out += cur
        cur = index.nodes.getValue(cur).parent
    }
    return out
}

fun descendantsOf(index: GroupIndex, key: GroupKey): List<GroupKey> {
    val out = mutableListOf<GroupKey>()
    val stack = ArrayDeque(index.nodes[key]?.children ?: emptyList())
    while (stack.isNotEmpty()) {
        val k = stack.removeLast()
        out += k
        stack.addAll(index.nodes[k]?.children ?: emptyList())
    }
    return out
}

/** Tri « naturel » : 1A < 2A < 10A. */
val naturalOrder: Comparator<String> = Comparator { a, b ->
    val ra = Regex("""\d+|\D+""").findAll(a).map { it.value }.toList()
    val rb = Regex("""\d+|\D+""").findAll(b).map { it.value }.toList()
    for (i in 0 until minOf(ra.size, rb.size)) {
        val x = ra[i]; val y = rb[i]
        val c = if (x[0].isDigit() && y[0].isDigit()) x.toBigInteger().compareTo(y.toBigInteger()) else x.compareTo(y, ignoreCase = true)
        if (c != 0) return@Comparator c
    }
    ra.size - rb.size
}

fun leavesOf(index: GroupIndex, promo: String): List<GroupKey> {
    val root = index.promos.firstOrNull { it.promo == promo }?.root ?: return emptyList()
    return (listOf(root) + descendantsOf(index, root))
        .filter { index.nodes.getValue(it).children.isEmpty() }
        .sortedWith(naturalOrder)
}

/** Groupes dont les cours concernent `key` : lui-même, ses ancêtres, et les groupes transversaux qui le recoupent. */
fun relevantGroupKeys(index: GroupIndex, key: GroupKey): Set<GroupKey> {
    val ancestors = ancestorsOf(index, key)
    val out = LinkedHashSet(ancestors.ifEmpty { listOf(key) })
    val overlap = out + descendantsOf(index, key)
    for (t in index.transversal) if (t.conflicts.any { it in overlap }) out += t.key
    return out
}
