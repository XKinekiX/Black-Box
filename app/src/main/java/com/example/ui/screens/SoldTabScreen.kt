package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.PosCard
import com.example.ui.components.PosTextField
import com.example.ui.components.monoNumericStyle
import com.example.ui.theme.appStrings
import com.example.ui.theme.posColors
import com.example.ui.viewmodel.AggregatedProductUi
import com.example.ui.viewmodel.SalesUiState
import com.example.ui.viewmodel.formatMoney
import com.example.ui.viewmodel.formatQtyForDisplay

@Composable
fun SoldTabScreen(
    uiState: SalesUiState,
    onSearchQueryChange: (String) -> Unit,
    onToggleChecked: (String) -> Unit,
    onInitialQtyChange: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = MaterialTheme.appStrings
    val remainingToVerify = uiState.totalAggregatedCount - uiState.checkedAggregatedCount

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp)
    ) {
        item {
            PosCard(
                borderColor = MaterialTheme.colorScheme.outline,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.dayTotalSalesLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$${formatMoney(uiState.dayTotalSales)}",
                        style = monoNumericStyle(fontSizeSp = 20, fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("day_total_sum")
                    )
                }
            }
        }

        item {
            PosTextField(
                value = uiState.inventorySearchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = strings.searchSoldPlaceholder,
                compact = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inventory_search_input")
            )
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.checkProgressLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val progressText = if (uiState.totalAggregatedCount == 0) {
                        "0 / 0"
                    } else {
                        strings.checkProgressValue(
                            uiState.checkedAggregatedCount,
                            uiState.totalAggregatedCount,
                            remainingToVerify
                        )
                    }
                    Text(
                        text = progressText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("check_progress_text")
                    )
                }
            }
        }

        if (uiState.totalAggregatedCount == 0) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = strings.noSoldProductsYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (uiState.aggregatedProducts.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.noSoldMatch(uiState.inventorySearchQuery.trim().uppercase()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(uiState.aggregatedProducts, key = { it.name }) { item ->
                AggregatedProductRow(
                    item = item,
                    onToggleChecked = { onToggleChecked(item.name) },
                    onInitialQtyChange = { onInitialQtyChange(item.name, it) }
                )
            }
        }
    }
}

@Composable
private fun AggregatedProductRow(
    item: AggregatedProductUi,
    onToggleChecked: () -> Unit,
    onInitialQtyChange: (String) -> Unit
) {
    val strings = MaterialTheme.appStrings
    val decoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None
    val contentAlpha = if (item.isChecked) 0.45f else 1f
    val slug = item.name.lowercase()
    val colors = MaterialTheme.posColors

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .testTag("sold_product_card_$slug")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(contentAlpha)
                    .clickable(onClick = onToggleChecked),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            textDecoration = decoration
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "$${formatMoney(item.unitPrice)} · $${formatMoney(item.total)}",
                        style = monoNumericStyle(fontSizeSp = 12, fontWeight = FontWeight.SemiBold)
                            .copy(textDecoration = decoration),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onToggleChecked),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (item.isChecked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surface
                            )
                            .border(
                                width = 1.6.dp,
                                color = if (item.isChecked) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                shape = RoundedCornerShape(4.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.isChecked) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = stringResource(R.string.cd_check_product),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            // Order requested: Inicio - Final - Vendido
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1.25f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = strings.colStart,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PosTextField(
                        value = item.initialQtyInput,
                        onValueChange = onInitialQtyChange,
                        placeholder = "0",
                        keyboardType = KeyboardType.Decimal,
                        textAlign = TextAlign.Center,
                        textStyle = monoNumericStyle(fontSizeSp = 13, fontWeight = FontWeight.Bold),
                        compact = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sold_initial_input_$slug")
                    )
                }

                Column(
                    modifier = Modifier.weight(0.9f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = strings.colEnd,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val remaining = item.remainingQty
                    val finalText = if (remaining != null) formatQtyForDisplay(remaining) else "--"
                    val finalColor = when {
                        remaining == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        remaining < 0.0 -> colors.deficit
                        remaining == 0.0 -> colors.success
                        else -> colors.cyan
                    }
                    Text(
                        text = finalText,
                        style = monoNumericStyle(fontSizeSp = 15, fontWeight = FontWeight.ExtraBold),
                        color = finalColor,
                        modifier = Modifier.testTag("sold_final_text_$slug")
                    )
                }

                Column(
                    modifier = Modifier.weight(0.9f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = strings.colSold,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatQtyForDisplay(item.qty),
                        style = monoNumericStyle(fontSizeSp = 14, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("sold_qty_text_$slug")
                    )
                }
            }
        }
    }
}
