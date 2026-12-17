package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ProductCatalogEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.SaleWithItems
import com.example.ui.components.PosCard
import com.example.ui.components.PosPrimaryButton
import com.example.ui.components.PosSectionTitle
import com.example.ui.components.PosSubtleButton
import com.example.ui.components.PosTextField
import com.example.ui.components.monoNumericStyle
import com.example.ui.theme.appStrings
import com.example.ui.theme.posColors
import com.example.ui.viewmodel.CartLineItem
import com.example.ui.viewmodel.SalesUiState
import com.example.ui.viewmodel.formatMoney
import com.example.ui.viewmodel.formatQtyForDisplay

@Composable
fun SellTabScreen(
    uiState: SalesUiState,
    isExpandedWidth: Boolean,
    onCashGivenChange: (String) -> Unit,
    onAddCartLine: () -> Unit,
    onRemoveCartLine: (Long) -> Unit,
    onStepCartQty: (Long, Int) -> Unit,
    onCartNameChange: (Long, String) -> Unit,
    onApplyCatalogProductToLine: (Long, ProductCatalogEntity) -> Unit,
    onOpenCatalogManager: () -> Unit,
    onCartQtyChange: (Long, String) -> Unit,
    onCartPriceChange: (Long, String) -> Unit,
    onCommitSale: () -> Unit,
    onToggleSaleExpanded: (Long) -> Unit,
    onCancelSale: (Long) -> Unit,
    onCancelSaleItem: (Long, Long, Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = MaterialTheme.appStrings
    var pendingCancelSale by remember { mutableStateOf<SaleWithItems?>(null) }
    var pendingCancelItem by remember { mutableStateOf<Pair<Long, SaleItemEntity>?>(null) }

    pendingCancelSale?.let { saleToCancel ->
        AlertDialog(
            onDismissRequest = { pendingCancelSale = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = strings.cancelFullSaleTitle,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Text(
                    text = strings.cancelFullSaleBody(formatMoney(saleToCancel.sale.total)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCancelSale(saleToCancel.sale.id)
                        pendingCancelSale = null
                    },
                    modifier = Modifier.testTag("confirm_cancel_sale_button")
                ) {
                    Text(
                        strings.cancelSaleConfirm,
                        color = MaterialTheme.posColors.deficit,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCancelSale = null }) {
                    Text(strings.cancelButton, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        )
    }

    pendingCancelItem?.let { (saleId, item) ->
        AlertDialog(
            onDismissRequest = { pendingCancelItem = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = strings.cancelItemTitle,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Text(
                    text = strings.cancelItemBody(
                        item.name,
                        formatQtyForDisplay(item.qty),
                        formatMoney(item.price),
                        formatMoney(item.total)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (item.qty > 1.0) {
                        TextButton(
                            onClick = {
                                onCancelSaleItem(saleId, item.id, 1.0)
                                pendingCancelItem = null
                            },
                            modifier = Modifier.testTag("confirm_cancel_one_item_button")
                        ) {
                            Text(
                                strings.subtractOne,
                                color = MaterialTheme.posColors.cyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            onCancelSaleItem(saleId, item.id, null)
                            pendingCancelItem = null
                        },
                        modifier = Modifier.testTag("confirm_cancel_all_item_button")
                    ) {
                        Text(
                            if (item.qty > 1.0) strings.cancelAll else strings.cancelSingle,
                            color = MaterialTheme.posColors.deficit,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCancelItem = null }) {
                    Text(strings.backButton, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        )
    }

    if (isExpandedWidth) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LazyColumn(
                modifier = Modifier.weight(1.15f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                item {
                    CartFormCard(
                        cartItems = uiState.activeCart,
                        catalog = uiState.catalog,
                        onAddCartLine = onAddCartLine,
                        onRemoveCartLine = onRemoveCartLine,
                        onStepCartQty = onStepCartQty,
                        onCartNameChange = onCartNameChange,
                        onApplyCatalogProduct = onApplyCatalogProductToLine,
                        onOpenCatalogManager = onOpenCatalogManager,
                        onCartQtyChange = onCartQtyChange,
                        onCartPriceChange = onCartPriceChange,
                        onCommitSale = onCommitSale
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.weight(0.95f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                item {
                    TopChargeBox(
                        cartTotal = uiState.cartTotal,
                        cashGivenInput = uiState.cashGivenInput,
                        changeDiff = uiState.changeDiff,
                        activeCart = uiState.activeCart,
                        onCashGivenChange = onCashGivenChange
                    )
                }
                item {
                    SalesHistoryCard(
                        sales = uiState.sales,
                        expandedSaleIds = uiState.expandedSaleIds,
                        onToggleSaleExpanded = onToggleSaleExpanded,
                        onRequestCancelSale = { pendingCancelSale = it },
                        onRequestCancelSaleItem = { saleId, item -> pendingCancelItem = saleId to item }
                    )
                }
            }
        }
    } else {
        LazyColumn(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 32.dp)
        ) {
            item {
                TopChargeBox(
                    cartTotal = uiState.cartTotal,
                    cashGivenInput = uiState.cashGivenInput,
                    changeDiff = uiState.changeDiff,
                    activeCart = uiState.activeCart,
                    onCashGivenChange = onCashGivenChange
                )
            }
            item {
                CartFormCard(
                    cartItems = uiState.activeCart,
                    catalog = uiState.catalog,
                    onAddCartLine = onAddCartLine,
                    onRemoveCartLine = onRemoveCartLine,
                    onStepCartQty = onStepCartQty,
                    onCartNameChange = onCartNameChange,
                    onApplyCatalogProduct = onApplyCatalogProductToLine,
                    onOpenCatalogManager = onOpenCatalogManager,
                    onCartQtyChange = onCartQtyChange,
                    onCartPriceChange = onCartPriceChange,
                    onCommitSale = onCommitSale
                )
            }
            item {
                SalesHistoryCard(
                    sales = uiState.sales,
                    expandedSaleIds = uiState.expandedSaleIds,
                    onToggleSaleExpanded = onToggleSaleExpanded,
                    onRequestCancelSale = { pendingCancelSale = it },
                    onRequestCancelSaleItem = { saleId, item -> pendingCancelItem = saleId to item }
                )
            }
        }
    }
}

@Composable
private fun TopChargeBox(
    cartTotal: Double,
    cashGivenInput: String,
    changeDiff: Double?,
    activeCart: List<CartLineItem>,
    onCashGivenChange: (String) -> Unit
) {
    val strings = MaterialTheme.appStrings
    PosCard(
        borderColor = MaterialTheme.colorScheme.outline,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = strings.totalToCharge,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$${formatMoney(cartTotal)}",
                style = monoNumericStyle(fontSizeSp = 26, fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("cart_total_display")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PosTextField(
                value = cashGivenInput,
                onValueChange = onCashGivenChange,
                placeholder = strings.cashGivenPlaceholder,
                keyboardType = KeyboardType.Decimal,
                textStyle = monoNumericStyle(fontSizeSp = 15, fontWeight = FontWeight.SemiBold),
                modifier = Modifier
                    .weight(1.1f)
                    .testTag("cash_given_input")
            )
            Box(
                modifier = Modifier.weight(1.3f),
                contentAlignment = Alignment.CenterEnd
            ) {
                val (labelText, labelColor) = when {
                    changeDiff == null -> "${strings.changePrefix} $0.00" to MaterialTheme.colorScheme.onSurfaceVariant
                    changeDiff >= 0.0 -> "${strings.changePrefix} $${formatMoney(changeDiff)}" to MaterialTheme.posColors.success
                    else -> "${strings.missingPrefix} $${formatMoney(-changeDiff)}" to MaterialTheme.posColors.deficit
                }
                Text(
                    text = labelText,
                    style = monoNumericStyle(fontSizeSp = 14, fontWeight = FontWeight.Bold),
                    color = labelColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.testTag("change_display")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(6.dp))

        val validItems = activeCart.filter { it.qty > 0.0 && it.price > 0.0 }
        if (validItems.isEmpty()) {
            Text(
                text = strings.addProductsHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(
                modifier = Modifier.heightIn(max = 96.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                validItems.forEach { item ->
                    val name = item.name.trim().ifEmpty { strings.productPlaceholder }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "$name (${formatQtyForDisplay(item.qty)} × $${formatMoney(item.price)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$${formatMoney(item.subtotal)}",
                            style = monoNumericStyle(fontSizeSp = 12, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CartFormCard(
    cartItems: List<CartLineItem>,
    catalog: List<ProductCatalogEntity>,
    onAddCartLine: () -> Unit,
    onRemoveCartLine: (Long) -> Unit,
    onStepCartQty: (Long, Int) -> Unit,
    onCartNameChange: (Long, String) -> Unit,
    onApplyCatalogProduct: (Long, ProductCatalogEntity) -> Unit,
    onOpenCatalogManager: () -> Unit,
    onCartQtyChange: (Long, String) -> Unit,
    onCartPriceChange: (Long, String) -> Unit,
    onCommitSale: () -> Unit
) {
    val strings = MaterialTheme.appStrings
    PosCard {
        PosSectionTitle(
            title = strings.productsHeader,
            trailing = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PosSubtleButton(
                        onClick = onOpenCatalogManager,
                        borderColor = MaterialTheme.posColors.cyan.copy(alpha = 0.6f),
                        contentColor = MaterialTheme.posColors.cyan,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("open_catalog_manager_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Bookmarks,
                            contentDescription = stringResource(R.string.cd_manage_catalog),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.catalogCountLabel(catalog.size),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    PosSubtleButton(
                        onClick = onAddCartLine,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("add_cart_line_button")
                    ) {
                        Text(strings.addLine, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            cartItems.forEachIndexed { idx, item ->
                CartLineRow(
                    item = item,
                    index = idx,
                    catalog = catalog,
                    onRemove = { onRemoveCartLine(item.id) },
                    onStepQty = { delta -> onStepCartQty(item.id, delta) },
                    onNameChange = { onCartNameChange(item.id, it) },
                    onApplyCatalogProduct = { onApplyCatalogProduct(item.id, it) },
                    onQtyChange = { onCartQtyChange(item.id, it) },
                    onPriceChange = { onCartPriceChange(item.id, it) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        PosPrimaryButton(
            onClick = onCommitSale,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("commit_sale_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.Save,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(strings.saveSale, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun CartLineRow(
    item: CartLineItem,
    index: Int,
    catalog: List<ProductCatalogEntity>,
    onRemove: () -> Unit,
    onStepQty: (Int) -> Unit,
    onNameChange: (String) -> Unit,
    onApplyCatalogProduct: (ProductCatalogEntity) -> Unit,
    onQtyChange: (String) -> Unit,
    onPriceChange: (String) -> Unit
) {
    val strings = MaterialTheme.appStrings
    val suggestions = remember(item.name, catalog) {
        val query = item.name.trim().replace(Regex("\\s+"), " ").uppercase()
        if (query.isEmpty()) {
            catalog.take(8)
        } else {
            catalog.filter { it.name.contains(query) && it.name != query }.take(6)
        }
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PosTextField(
                    value = item.name,
                    onValueChange = onNameChange,
                    placeholder = strings.productPlaceholder,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cart_item_name_$index")
                )
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .border(1.dp, MaterialTheme.posColors.dangerBorder, RoundedCornerShape(6.dp))
                        .testTag("cart_item_delete_$index")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_delete_line),
                        tint = MaterialTheme.posColors.deficit,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (suggestions.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(suggestions, key = { it.name }) { match ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onApplyCatalogProduct(match) }
                        ) {
                            Text(
                                text = if (match.price > 0) "${match.name} ($${formatMoney(match.price)})" else match.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StepperIconButton(
                    icon = Icons.Outlined.Remove,
                    contentDescription = stringResource(R.string.cd_decrease_qty),
                    onClick = { onStepQty(-1) },
                    modifier = Modifier.testTag("cart_item_minus_$index")
                )
                PosTextField(
                    value = item.qtyInput,
                    onValueChange = onQtyChange,
                    placeholder = strings.qtyPlaceholder,
                    keyboardType = KeyboardType.Decimal,
                    textAlign = TextAlign.Center,
                    textStyle = monoNumericStyle(fontSizeSp = 13),
                    compact = true,
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("cart_item_qty_$index")
                )
                StepperIconButton(
                    icon = Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.cd_increase_qty),
                    onClick = { onStepQty(1) },
                    modifier = Modifier.testTag("cart_item_plus_$index")
                )
                PosTextField(
                    value = item.priceInput,
                    onValueChange = onPriceChange,
                    placeholder = strings.pricePlaceholder,
                    keyboardType = KeyboardType.Decimal,
                    textAlign = TextAlign.End,
                    textStyle = monoNumericStyle(fontSizeSp = 13),
                    compact = true,
                    modifier = Modifier
                        .weight(1.15f)
                        .testTag("cart_item_price_$index")
                )
                Text(
                    text = "=",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$${formatMoney(item.subtotal)}",
                    style = monoNumericStyle(fontSizeSp = 13, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("cart_item_subtotal_$index")
                )
            }
        }
    }
}

@Composable
private fun StepperIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun SalesHistoryCard(
    sales: List<SaleWithItems>,
    expandedSaleIds: Set<Long>,
    onToggleSaleExpanded: (Long) -> Unit,
    onRequestCancelSale: (SaleWithItems) -> Unit,
    onRequestCancelSaleItem: (Long, SaleItemEntity) -> Unit
) {
    val strings = MaterialTheme.appStrings
    PosCard {
        PosSectionTitle(title = strings.salesDoneTitle(sales.size))

        if (sales.isEmpty()) {
            Text(
                text = strings.noSalesYet,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                sales.forEachIndexed { idx, saleWithItems ->
                    val saleNumber = sales.size - idx
                    val isExpanded = saleWithItems.sale.id in expandedSaleIds

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { onToggleSaleExpanded(saleWithItems.sale.id) }
                                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                                    .testTag("sale_history_header_$saleNumber"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "#$saleNumber",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "[${saleWithItems.sale.timestamp}]",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = strings.productsCountTag(saleWithItems.items.size),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "$${formatMoney(saleWithItems.sale.total)}",
                                        style = monoNumericStyle(fontSizeSp = 13),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    IconButton(
                                        onClick = { onRequestCancelSale(saleWithItems) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(36.dp)
                                            .testTag("delete_sale_quick_button_$saleNumber")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = stringResource(R.string.cd_delete_sale_quick),
                                            tint = MaterialTheme.posColors.deficit,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isExpanded) {
                                            Icons.Outlined.KeyboardArrowUp
                                        } else {
                                            Icons.Outlined.KeyboardArrowDown
                                        },
                                        contentDescription = stringResource(
                                            if (isExpanded) R.string.cd_collapse_sale else R.string.cd_expand_sale
                                        ),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = strings.saleBreakdownHint,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                    saleWithItems.items.forEachIndexed { itemIdx, item ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${item.name} (${formatQtyForDisplay(item.qty)} × $${formatMoney(item.price)})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "$${formatMoney(item.total)}",
                                                style = monoNumericStyle(fontSizeSp = 12, fontWeight = FontWeight.Medium),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            IconButton(
                                                onClick = { onRequestCancelSaleItem(saleWithItems.sale.id, item) },
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .border(
                                                        1.dp,
                                                        MaterialTheme.posColors.dangerBorder,
                                                        RoundedCornerShape(6.dp)
                                                    )
                                                    .testTag("cancel_sale_item_${saleNumber}_$itemIdx")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Close,
                                                    contentDescription = stringResource(R.string.cd_cancel_sale_item),
                                                    tint = MaterialTheme.posColors.deficit,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = strings.totalUpper,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "$${formatMoney(saleWithItems.sale.total)}",
                                            style = monoNumericStyle(fontSizeSp = 13),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    PosSubtleButton(
                                        onClick = { onRequestCancelSale(saleWithItems) },
                                        borderColor = MaterialTheme.posColors.dangerBorder,
                                        contentColor = MaterialTheme.posColors.deficit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 40.dp)
                                            .testTag("cancel_sale_button_$saleNumber")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.cancelThisSale, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
