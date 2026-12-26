package com.redstar.redefinebili.roaming

import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class FavoriteTest {
    private class Entry
    private data class Item(val a: Int)
    private class Service(val b: Map<Int, Any>)
    private class Tap(val a: Int, val b: Any, val c: Any) : () -> Unit {
        override fun invoke() = error("binding must not perform an action")
    }
    private class Hold(val a: Int, val b: Any, val c: Any) : () -> Unit {
        override fun invoke() = error("binding must not open the picker by itself")
    }
    private class TapRoute(val a: Int, val b: Any) : (Int) -> Unit {
        override fun invoke(id: Int) = error("must not click")
    }
    private class HoldRoute(val a: Int, val b: Any) : (Int) -> Unit {
        override fun invoke(id: Int) = error("must not long press")
    }
    private class TypedTap(val a: Int, val b: (Int) -> Unit, val c: Any)
    private class TypedHold(val a: Int, val b: (Int) -> Unit, val c: Any)

    private val binding = FavoriteItemBinding(
        Item::class.java,
        FavoriteGesture(Tap::class.java, TapRoute::class.java, 0, 1, Any::class.java),
        FavoriteGesture(Hold::class.java, HoldRoute::class.java, 0, 4, Any::class.java),
        Service::class.java, Entry::class.java,
    )
    private val favorite = Item(4)
    private val service = Service(mapOf(4 to Entry()))
    private val click = Tap(0, TapRoute(1, service), favorite)
    private val picker = Hold(0, HoldRoute(4, service), favorite)

    private fun args(row: Item = favorite, tap: Any? = click, hold: Any? = picker): List<Any?> =
        listOf(row, null, Any(), tap, hold, Any(), Any(), Any(), null, null, Any(), 0)

    @Test fun legacyOnlyRemapsTheExactTapEventAndForwardsTheContinuation() {
        val tap = Item(4)
        val hold = Item(4)
        val continuation = Any()
        val source = listOf(tap, continuation)
        val mapped = checkNotNull(favoriteEventArgs(source, tap, hold))
        assertSame(tap, source[0])
        assertSame(hold, mapped[0])
        assertSame(continuation, mapped[1])
        assertNull(favoriteEventArgs(listOf(hold, continuation), tap, hold))
        assertNull(favoriteEventArgs(listOf(Item(4), continuation), tap, hold))
        assertNull(favoriteEventArgs(listOf(tap), tap, hold))
    }

    @Test fun composeReusesExistingPickerWithoutExecutingEitherCallback() {
        val source = args()
        val mapped = checkNotNull(binding.pickerArgs(source))
        assertSame(click, source[3])
        for (i in source.indices) assertSame(if (i == 3) picker else source[i], mapped[i])
        assertSame(picker, binding.pickerArgs(args(row = favorite.copy()))?.get(3))
        assertNull(binding.pickerArgs(mapped.toList()))
    }

    @Test fun typedCallbacksMustMatchBothMergedBranchesAndTheSameService() {
        val typed = FavoriteItemBinding(
            Item::class.java,
            FavoriteGesture(TypedTap::class.java, TapRoute::class.java, 1, 3, Function1::class.java),
            FavoriteGesture(TypedHold::class.java, HoldRoute::class.java, 1, 2, Function1::class.java),
            Service::class.java, Entry::class.java,
        )
        val tap = TypedTap(1, TapRoute(3, service), favorite)
        val hold = TypedHold(1, HoldRoute(2, service), favorite)
        fun map(first: Any = tap, second: Any = hold) = typed.pickerArgs(args(favorite, first, second))
        assertSame(hold, map()?.get(3))
        assertNull(map(TypedTap(0, tap.b, favorite)))
        assertNull(map(TypedTap(1, TapRoute(1, service), favorite)))
        assertNull(map(second = TypedHold(1, HoldRoute(4, service), favorite)))
        assertNull(map(second = TypedHold(1, HoldRoute(2, Service(service.b)), favorite)))
        assertNull(map(click, picker))
    }

    @Test fun otherButtonsAndMismatchedOwnersOrEntriesAreNotRebound() {
        val other = Item(1)
        assertNull(binding.pickerArgs(args(other, Tap(0, click.b, other), Hold(0, picker.b, other))))
        assertNull(binding.pickerArgs(args(hold = Hold(0, picker.b, Item(4)))))
        assertNull(binding.pickerArgs(args(hold = Hold(0, HoldRoute(4, Service(service.b)), favorite))))
        val wrong = Service(mapOf(4 to Any()))
        val wrongTap = Tap(0, TapRoute(1, wrong), favorite)
        val wrongHold = Hold(0, HoldRoute(4, wrong), favorite)
        assertNull(binding.pickerArgs(args(favorite, wrongTap, wrongHold)))
    }

    @Test fun unknownLambdaBranchesAndMissingArgumentsPassThrough() {
        assertNull(binding.pickerArgs(args(tap = Tap(1, click.b, favorite))))
        assertNull(binding.pickerArgs(args(tap = Tap(0, TapRoute(0, service), favorite))))
        assertNull(binding.pickerArgs(args(hold = Hold(1, picker.b, favorite))))
        assertNull(binding.pickerArgs(args(hold = Hold(0, HoldRoute(3, service), favorite))))
        assertNull(binding.pickerArgs(args(hold = Hold(0, click.b, favorite))))
        assertNull(binding.pickerArgs(args(hold = null)))
        assertNull(binding.pickerArgs(args().dropLast(1)))
    }
}
