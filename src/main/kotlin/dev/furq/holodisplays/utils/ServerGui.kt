package dev.furq.holodisplays.utils

import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.SimpleContainer
import net.minecraft.world.SimpleMenuProvider
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.AnvilMenu
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.inventory.DispenserMenu
import net.minecraft.world.inventory.MenuType
import net.minecraft.world.item.ItemStack
import net.minecraft.world.inventory.ClickType as VanillaClickType

// Mouse button of a slot click, named like sgui's so the menus read the same
enum class ClickType(val isLeft: Boolean = false, val isMiddle: Boolean = false) {
    MOUSE_LEFT(isLeft = true), MOUSE_LEFT_SHIFT(isLeft = true), MOUSE_RIGHT, MOUSE_MIDDLE(isMiddle = true), OTHER
}

typealias GuiCallback = (index: Int, type: ClickType, action: VanillaClickType, gui: ServerGui) -> Unit

private val CHEST_TYPES = listOf(MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3, MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6)

/**
 * A vanilla chest or dispenser menu whose slots run callbacks and never move items. Stands in for sgui's SimpleGui,
 * which is Fabric only. Clicks are never passed to the vanilla menu, so the next broadcast puts back whatever the
 * client predicted.
 */
open class ServerGui(private val type: MenuType<*>, private val player: ServerPlayer) {
    var title: Component = Component.empty()
    private val items = HashMap<Int, ItemStack>()
    private val callbacks = HashMap<Int, GuiCallback>()
    private var menu: AbstractContainerMenu? = null

    fun setSlot(index: Int, stack: ItemStack, callback: GuiCallback? = null) {
        items[index] = stack
        if (callback == null) callbacks.remove(index) else callbacks[index] = callback
        menu?.getSlot(index)?.set(stack)
    }

    fun open() {
        player.openMenu(SimpleMenuProvider({ id, inventory, _ ->
            createMenu(id, inventory).also { created ->
                items.forEach { (index, stack) -> created.getSlot(index).set(stack) }
                menu = created
            }
        }, title))
    }

    // As in sgui, a menu that another one already replaced has nothing to close: a prompt closes itself after its
    // callback opened the next prompt
    fun close() {
        if (menu != null && player.containerMenu === menu) player.closeContainer()
    }

    protected fun click(slot: Int, button: Int, action: VanillaClickType) {
        val type = when {
            action == VanillaClickType.PICKUP -> if (button == 1) ClickType.MOUSE_RIGHT else ClickType.MOUSE_LEFT
            action == VanillaClickType.QUICK_MOVE && button == 0 -> ClickType.MOUSE_LEFT_SHIFT
            action == VanillaClickType.CLONE -> ClickType.MOUSE_MIDDLE
            else -> ClickType.OTHER
        }
        callbacks[slot]?.invoke(slot, type, action, this)
    }

    protected open fun createMenu(id: Int, inventory: Inventory): AbstractContainerMenu {
        if (type == MenuType.GENERIC_3x3) {
            return object : DispenserMenu(id, inventory, SimpleContainer(9)) {
                override fun clicked(slot: Int, button: Int, action: VanillaClickType, player: Player) = click(slot, button, action)
                override fun quickMoveStack(player: Player, index: Int): ItemStack = ItemStack.EMPTY
            }
        }
        val rows = CHEST_TYPES.indexOf(type) + 1
        require(rows > 0) { "Unsupported menu type $type" }
        return object : ChestMenu(type, id, inventory, SimpleContainer(rows * 9), rows) {
            override fun clicked(slot: Int, button: Int, action: VanillaClickType, player: Player) = click(slot, button, action)
            override fun quickMoveStack(player: Player, index: Int): ItemStack = ItemStack.EMPTY
        }
    }
}

/**
 * An anvil whose rename box is a text prompt. Stands in for sgui's AnvilInputGui: every edit of the box calls
 * [onInput], and the slots run callbacks like [ServerGui].
 */
abstract class AnvilInputGui(player: ServerPlayer) : ServerGui(MenuType.ANVIL, player) {
    abstract fun onInput(text: String)

    override fun createMenu(id: Int, inventory: Inventory): AbstractContainerMenu = object : AnvilMenu(id, inventory) {
        override fun clicked(slot: Int, button: Int, action: VanillaClickType, player: Player) = click(slot, button, action)
        override fun quickMoveStack(player: Player, index: Int): ItemStack = ItemStack.EMPTY
        override fun createResult() {}
        override fun setItemName(name: String): Boolean {
            onInput(name)
            return true
        }
    }
}
