package io.github.rosemoe.sora.widget

import com.rk.extension.api.DisposableManager
import com.rk.extension.api.XedExtensionPoint
import io.github.rosemoe.sora.event.Event
import io.github.rosemoe.sora.event.EventManager
import io.github.rosemoe.sora.event.EventReceiver
import io.github.rosemoe.sora.event.SubscriptionReceipt

/**
 * Subscribes to editor events of type [T] and registers the subscription with [dm] so it is unsubscribed when [dm] is
 * disposed.
 */
@XedExtensionPoint
fun <T : Event> CodeEditor.subscribeEvent(
    eventType: Class<T>,
    receiver: EventReceiver<T>,
    dm: DisposableManager,
): SubscriptionReceipt<T> {
    val receipt = subscribeEvent(eventType, receiver)
    dm.register(receipt) { it.unsubscribe() }
    return receipt
}

/**
 * Subscribes to editor events of type [T] and registers the subscription with [dm] so it is unsubscribed when [dm] is
 * disposed.
 */
@XedExtensionPoint
inline fun <reified T : Event> CodeEditor.subscribeEvent(
    receiver: EventReceiver<T>,
    dm: DisposableManager,
): SubscriptionReceipt<T> = subscribeEvent(T::class.java, receiver, dm)

/**
 * Subscribes to editor events of type [T] and registers the subscription with [dm] so it is unsubscribed when [dm] is
 * disposed.
 */
@XedExtensionPoint
fun <T : Event> CodeEditor.subscribeAlways(
    eventType: Class<T>,
    receiver: EventManager.NoUnsubscribeReceiver<T>,
    dm: DisposableManager,
): SubscriptionReceipt<T> {
    val receipt = subscribeAlways(eventType, receiver)
    dm.register(receipt) { it.unsubscribe() }
    return receipt
}

/**
 * Subscribes to editor events of type [T] and registers the subscription with [dm] so it is unsubscribed when [dm] is
 * disposed.
 */
@XedExtensionPoint
inline fun <reified T : Event> CodeEditor.subscribeAlways(
    receiver: EventManager.NoUnsubscribeReceiver<T>,
    dm: DisposableManager,
): SubscriptionReceipt<T> = subscribeAlways(T::class.java, receiver, dm)
