package com.yagay.hook

/** Reciprocal vertical chain verification; the host supplies actual layout records. */
object CommonVerticalChain {
    data class Node(val id:Int,val topToTop:Int,val topToBottom:Int,val bottomToTop:Int,val bottomToBottom:Int)
    @JvmStatic fun order(parentId:Int,nodes:List<Node>):List<Int>?{
        if(nodes.size !in 2..24||nodes.any{it.id<=0}||nodes.map{it.id}.distinct().size!=nodes.size)return null
        val byId=nodes.associateBy{it.id}
        fun parent(id:Int)=id==0||(parentId>0&&id==parentId)
        val head=nodes.singleOrNull{parent(it.topToTop)&&it.bottomToTop in byId}?:return null
        val result=ArrayList<Int>();val seen=HashSet<Int>()
        var current=head
        while(true){
            if(!seen.add(current.id))return null
            result.add(current.id)
            if(current.bottomToTop<=0){
                if(!parent(current.bottomToBottom))return null
                break
            }
            val next=byId[current.bottomToTop]?:return null
            if(next.topToBottom!=current.id)return null
            current=next
        }
        return result.takeIf{it.size>=2}
    }
}
