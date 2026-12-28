package ru.nyxsed.combobreaker.core.background

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import ru.nyxsed.combobreaker.MainActivity
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.domain.background.WishlistScanNotice
import ru.nyxsed.combobreaker.core.domain.background.WishlistScanNotifier
import java.text.NumberFormat
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/** Shows one summary notification for all wish list changes found by a scan. */
@Singleton
class SystemWishlistScanNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) : WishlistScanNotifier {

    private val nextId = AtomicInteger(FIRST_ID)

    override fun notify(notice: WishlistScanNotice) {
        if (notice.isEmpty || !isAllowed()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.price_drop_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_WISHLIST, true)
        }
        val open = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val format = NumberFormat.getIntegerInstance()
        val lines = buildList {
            notice.priceDrops.forEach { drop ->
                val line = buildString {
                    append(
                        context.getString(
                            R.string.wishlist_notice_price_line,
                            drop.cardName,
                            format.format(drop.newPrice),
                            format.format(drop.oldPrice),
                        ),
                    )
                    drop.seller?.takeIf { it.isNotBlank() }?.let {
                        append(context.getString(R.string.wishlist_notice_seller, it))
                    }
                }
                add(line)
            }
            notice.auctions.forEach { match ->
                val line = buildString {
                    append(
                        context.getString(
                            R.string.wishlist_notice_auction_line,
                            match.lot.title,
                            format.format(match.lot.price),
                        ),
                    )
                    match.lot.buyNowPrice?.takeIf { it > 0 }?.let {
                        append(
                            context.getString(
                                R.string.wishlist_notice_auction_buy_now,
                                format.format(it),
                            ),
                        )
                    }
                    match.lot.sellerName?.takeIf { it.isNotBlank() }?.let {
                        append(context.getString(R.string.wishlist_notice_seller, it))
                    }
                }
                add(line)
            }
        }
        val shown = lines.take(MAX_LINES)
        val text = buildString {
            append(shown.joinToString("\n"))
            val rest = lines.size - shown.size
            if (rest > 0) {
                append('\n')
                append(context.getString(R.string.wishlist_notice_more, rest))
            }
        }
        val total = notice.priceDrops.size + notice.auctions.size
        val title = when {
            notice.priceDrops.isNotEmpty() && notice.auctions.isNotEmpty() ->
                context.getString(R.string.wishlist_notice_title_both, total)
            notice.priceDrops.isNotEmpty() ->
                context.getString(R.string.wishlist_notice_title_prices, notice.priceDrops.size)
            else -> context.getString(R.string.wishlist_notice_title_auctions, notice.auctions.size)
        }
        val single = when {
            total == 1 && notice.priceDrops.isNotEmpty() -> notice.priceDrops.single().url
            total == 1 && notice.auctions.isNotEmpty() -> notice.auctions.single().lot.url
            else -> null
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(shown.firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
        single?.takeIf { it.startsWith("https://") }?.let { url ->
            val view = PendingIntent.getActivity(
                context,
                1,
                Intent(Intent.ACTION_VIEW, Uri.parse(url)),
                PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                R.drawable.ic_launcher_monochrome,
                context.getString(R.string.wishlist_notice_open_source),
                view,
            )
        }
        try {
            manager.notify(nextId.getAndIncrement(), builder.build())
        } catch (_: SecurityException) {
            // The permission was taken away meanwhile.
        }
    }

    private fun isAllowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    private companion object {
        const val CHANNEL_ID = "wishlist_price_drops"

        /** Below the ids of AI result notifications. */
        const val FIRST_ID = 10_000

        /** Long summaries are cut; the rest is counted in the last line. */
        const val MAX_LINES = 8
    }
}
