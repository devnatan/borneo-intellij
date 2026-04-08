package me.saiintbrisson.intellij.borneo.kdl

sealed class KdlValue {
    fun asString(): String? = when (this) {
        is KdlString -> value
        else -> null
    }

    fun asLong(): Long? = when (this) {
        is KdlInt -> value
        is KdlFloat -> value.toLong()
        else -> null
    }

    fun asBoolean(): Boolean? = when (this) {
        is KdlBoolean -> value
        else -> null
    }

    data class KdlString(val value: String) : KdlValue()
    data class KdlInt(val value: Long) : KdlValue()
    data class KdlFloat(val value: Double) : KdlValue()
    data class KdlBoolean(val value: Boolean) : KdlValue()
    data object KdlNull : KdlValue()
}

data class KdlNode(
    val name: String,
    val arguments: List<KdlValue>,
    val properties: Map<String, KdlValue>,
    val children: List<KdlNode>,
) {
    fun getArgument(index: Int): KdlValue? =
        arguments.getOrNull(index)

    fun getProperty(name: String): KdlValue? =
        properties[name]

    fun getChild(name: String): KdlNode? =
        children.firstOrNull { it.name == name }

    fun getChildren(name: String): List<KdlNode> =
        children.filter { it.name == name }
}

data class KdlDocument(val nodes: List<KdlNode>)
