package io.github.rosemoe.sora.event

import com.rk.extension.api.DisposableManager
import com.rk.extension.api.XedExtensionPoint

/**
 * Subscribes to events of type [T] and registers the subscription with [dm] so it is unsubscribed when [dm] is
 * disposed.
 */
@XedExtensionPoint
fun <T : Event> EventManager.subscribe(
    eventType: Class<T>,
    receiver: EventReceiver<T>,
    dm: DisposableManager,
): SubscriptionReceipt<T> = subscribeEvent(eventType, receiver, dm)

/**
 * Subscribes to events of type [T] and registers the subscription with [dm] so it is unsubscribed when [dm] is
 * disposed.
 */
@XedExtensionPoint
inline fun <reified T : Event> EventManager.subscribe(
    receiver: EventReceiver<T>,
    dm: DisposableManager,
): SubscriptionReceipt<T> = subscribeEvent(T::class.java, receiver, dm)

/**
 * Subscribes to events of type [T] and registers the subscription with [dm] so it is unsubscribed when [dm] is
 * disposed.
 */
@XedExtensionPoint
fun <T : Event> EventManager.subscribeEvent(
    eventType: Class<T>,
    receiver: EventReceiver<T>,
    dm: DisposableManager,
): SubscriptionReceipt<T> {
    val receipt = subscribeEvent(eventType, receiver)
    dm.register(receipt) { it.unsubscribe() }
    return receipt
}

/**
 * Subscribes to events of type [T] and registers the subscription with [dm] so it is unsubscribed when [dm] is
 * disposed.
 */
@XedExtensionPoint
inline fun <reified T : Event> EventManager.subscribeEvent(
    receiver: EventReceiver<T>,
    dm: DisposableManager,
): SubscriptionReceipt<T> = subscribeEvent(T::class.java, receiver, dm)

/**
 * Subscribes to events of type [T] and registers the subscription with [dm] so it is unsubscribed when [dm] is
 * disposed.
 */
@XedExtensionPoint
fun <T : Event> EventManager.subscribeAlways(
    eventType: Class<T>,
    receiver: EventManager.NoUnsubscribeReceiver<T>,
    dm: DisposableManager,
): SubscriptionReceipt<T> {
    val receipt = subscribeAlways(eventType, receiver)
    dm.register(receipt) { it.unsubscribe() }
    return receipt
}

/**
 * Subscribes to events of type [T] and registers the subscription with [dm] so it is unsubscribed when [dm] is
 * disposed.
 */
@XedExtensionPoint
inline fun <reified T : Event> EventManager.subscribeAlways(
    receiver: EventManager.NoUnsubscribeReceiver<T>,
    dm: DisposableManager,
): SubscriptionReceipt<T> = subscribeAlways(T::class.java, receiver, dm)
