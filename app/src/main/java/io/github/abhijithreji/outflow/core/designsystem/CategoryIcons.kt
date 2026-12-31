package io.github.abhijithreji.outflow.core.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingBasket
import androidx.compose.ui.graphics.vector.ImageVector

object CategoryIcons {
    val presets: List<Pair<String, ImageVector>> = listOf(
        "shopping_basket" to Icons.Default.ShoppingBasket,
        "restaurant" to Icons.Default.Restaurant,
        "local_gas_station" to Icons.Default.LocalGasStation,
        "bolt" to Icons.Default.Bolt,
        "shopping_bag" to Icons.Default.ShoppingBag,
        "medical_services" to Icons.Default.MedicalServices,
        "credit_card" to Icons.Default.CreditCard,
        "category" to Icons.Default.Category,
        "home" to Icons.Default.Home,
        "account_balance" to Icons.Default.AccountBalance,
        "savings" to Icons.Default.Savings,
        "payment" to Icons.Default.Payment,
        "receipt_long" to Icons.AutoMirrored.Filled.ReceiptLong,
        "account_balance_wallet" to Icons.Default.AccountBalanceWallet,
        "shield" to Icons.Default.Shield,
    )

    val colorPresets: List<Pair<String, Long>> = listOf(
        "Blue" to 0xFF8AB4F8,
        "Green" to 0xFF81C995,
        "Amber" to 0xFFF5BE62,
        "Coral" to 0xFFF28B82,
        "Teal" to 0xFF80CBC4,
        "Indigo" to 0xFF7986CB,
        "Purple" to 0xFFCE93D8,
        "Slate" to 0xFF90A4AE,
    )

    fun resolve(iconKey: String): ImageVector =
        presets.firstOrNull { it.first == iconKey }?.second ?: Icons.Default.Category
}
