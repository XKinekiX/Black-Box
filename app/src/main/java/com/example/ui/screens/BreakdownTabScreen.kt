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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DenominationEntity
import com.example.data.local.ExtraDeductionEntity
import com.example.data.local.TransferEntity
import com.example.ui.components.PosCard
import com.example.ui.components.PosSectionTitle
import com.example.ui.components.PosSubtleButton
import com.example.ui.components.PosTextField
import com.example.ui.components.PosWhatsAppButton
import com.example.ui.components.monoNumericStyle
import com.example.ui.theme.appStrings
import com.example.ui.theme.posColors
import com.example.ui.viewmodel.ReconciliationStatus
import com.example.ui.viewmodel.SalesUiState
import com.example.ui.viewmodel.formatMoney
import com.example.ui.viewmodel.formatQtyForDisplay
import kotlin.math.abs

@Composable
fun BreakdownTabScreen(
    uiState: SalesUiState,
    getDenominationValueInput: (DenominationEntity) -> String,
    getDenominationCountInput: (DenominationEntity) -> String,
    getTransferLabelInput: (TransferEntity) -> String,
    getTransferBaseInput: (TransferEntity) -> String,
    getTransferPctInput: (TransferEntity) -> String,
    getExtraDeductionConceptInput: (ExtraDeductionEntity) -> String,
    getExtraDeductionAmountInput: (ExtraDeductionEntity) -> String,
    onCopySalesFromTab1: () -> Unit,
    onManualSalesChange: (String) -> Unit,
    onSalaryChange: (String) -> Unit,
    onSalaryPctChange: (String) -> Unit,
    onSalaryPctModeChange: (String) -> Unit,
    onUsdAmountChange: (String) -> Unit,
    onUsdRateChange: (String) -> Unit,
    onAddTransfer: () -> Unit,
    onTransferLabelChange: (TransferEntity, String) -> Unit,
    onTransferBaseChange: (TransferEntity, String) -> Unit,
    onTransferPctChange: (TransferEntity, String) -> Unit,
    onRemoveTransfer: (Long) -> Unit,
    onAdminAmountChange: (String) -> Unit,
    onAdminNoteChange: (String) -> Unit,
    onRebateAmountChange: (String) -> Unit,
    onRebateNoteChange: (String) -> Unit,
    onAddExtraDeduction: () -> Unit,
    onExtraDeductionConceptChange: (ExtraDeductionEntity, String) -> Unit,
    onExtraDeductionAmountChange: (ExtraDeductionEntity, String) -> Unit,
    onRemoveExtraDeduction: (Long) -> Unit,
    onAddDenominationAtStart: () -> Unit,
    onDenominationValueChange: (DenominationEntity, String) -> Unit,
    onDenominationCountChange: (DenominationEntity, String) -> Unit,
    onRemoveDenomination: (Long) -> Unit,
    onShareWhatsApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val b = uiState.breakdown
    val colors = MaterialTheme.posColors
    val strings = MaterialTheme.appStrings

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 32.dp)
    ) {
        // 1. VENTA TOTAL
        item {
            PosCard {
                PosSectionTitle(
                    title = strings.sectionTotalSales,
                    trailing = {
                        PosSubtleButton(
                            onClick = onCopySalesFromTab1,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("copy_sales_button")
                        ) {
                            Text(strings.copyFromSales, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                )
                PosTextField(
                    value = b.manualSalesInput,
                    onValueChange = onManualSalesChange,
                    placeholder = "0.00",
                    keyboardType = KeyboardType.Decimal,
                    textStyle = monoNumericStyle(fontSizeSp = 20, fontWeight = FontWeight.Bold),
                    modifier = Modifier.testTag("manual_total_sales_input")
                )
            }
        }

        // 2. DESCUENTOS (todo en la misma ventana de Caja)
        item {
            PosCard {
                PosSectionTitle(title = strings.sectionDeductions)

                // Salario (Base + % opcional)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    val isGuaranteedBaseMode = b.salaryPctMode == "BASE"
                    val isEn = strings.languageCode == "en"
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.salaryTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 6.dp)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SalaryModeChip(
                                    label = strings.modePctBase,
                                    selected = isGuaranteedBaseMode,
                                    onClick = { onSalaryPctModeChange("BASE") },
                                    modifier = Modifier.testTag("salary_mode_base")
                                )
                                SalaryModeChip(
                                    label = strings.modePctSales,
                                    selected = !isGuaranteedBaseMode,
                                    onClick = { onSalaryPctModeChange("SALES") },
                                    modifier = Modifier.testTag("salary_mode_sales")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1.25f)) {
                                Text(
                                    text = strings.baseDollarLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                PosTextField(
                                    value = b.salaryInput,
                                    onValueChange = onSalaryChange,
                                    placeholder = "0.00",
                                    keyboardType = KeyboardType.Decimal,
                                    textStyle = monoNumericStyle(fontSizeSp = 14),
                                    modifier = Modifier.testTag("expense_salary_input")
                                )
                            }
                            Text(
                                text = if (isGuaranteedBaseMode) {
                                    if (isEn) "or" else "o"
                                } else {
                                    "+"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                            Column(modifier = Modifier.weight(0.95f)) {
                                Text(
                                    text = strings.pctOptionalLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                PosTextField(
                                    value = b.salaryPctInput,
                                    onValueChange = onSalaryPctChange,
                                    placeholder = "0",
                                    keyboardType = KeyboardType.Decimal,
                                    textStyle = monoNumericStyle(fontSizeSp = 14),
                                    modifier = Modifier.testTag("expense_salary_pct_input")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val detailLabel = if (b.salaryPct > 0.0) {
                                val pctStr = formatQtyForDisplay(b.salaryPct)
                                if (isGuaranteedBaseMode) {
                                    val pctOfSales = b.manualSales * (b.salaryPct / 100.0)
                                    val pctMoney = formatMoney(pctOfSales)
                                    when {
                                        b.salaryPctExtra > 0.005 && b.salaryBase > 0.0 -> {
                                            val extraMoney = formatMoney(b.salaryPctExtra)
                                            if (isEn) {
                                                "$pctStr% sales: $$pctMoney (+$$extraMoney over base)"
                                            } else {
                                                "$pctStr% venta: $$pctMoney (+$$extraMoney sobre fijo)"
                                            }
                                        }
                                        b.salaryPctExtra > 0.005 -> {
                                            if (isEn) "$pctStr% sales: $$pctMoney" else "$pctStr% venta: $$pctMoney"
                                        }
                                        else -> {
                                            if (isEn) {
                                                "$pctStr% sales: $$pctMoney (within base)"
                                            } else {
                                                "$pctStr% venta: $$pctMoney (no supera fijo)"
                                            }
                                        }
                                    }
                                } else {
                                    val extraMoney = formatMoney(b.salaryPctExtra)
                                    if (isEn) "+$pctStr% sales ($$extraMoney)" else "+$pctStr% venta ($$extraMoney)"
                                }
                            } else {
                                strings.noPctOnlyBase
                            }
                            Text(
                                text = detailLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 6.dp)
                            )
                            Text(
                                text = "${strings.totalPrefix} -$${formatMoney(b.salary)}",
                                style = monoNumericStyle(fontSizeSp = 13, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("salary_total_display")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Dólar (Cantidad x Multiplicador)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = strings.usdTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.usdQtyLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                PosTextField(
                                    value = b.usdAmountInput,
                                    onValueChange = onUsdAmountChange,
                                    placeholder = "0",
                                    keyboardType = KeyboardType.Decimal,
                                    textStyle = monoNumericStyle(fontSizeSp = 14),
                                    modifier = Modifier.testTag("expense_usd_amount_input")
                                )
                            }
                            Text(
                                text = "×",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.usdRateLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                PosTextField(
                                    value = b.usdRateInput,
                                    onValueChange = onUsdRateChange,
                                    placeholder = "0.00",
                                    keyboardType = KeyboardType.Decimal,
                                    textStyle = monoNumericStyle(fontSizeSp = 14),
                                    modifier = Modifier.testTag("expense_usd_rate_input")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = "${strings.totalSubtractPrefix} $${formatMoney(b.usdTotalCalculated)}",
                                style = monoNumericStyle(fontSizeSp = 13, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Transferencias múltiples (+ % Recargo)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.transfersTitle(uiState.transfers.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            PosSubtleButton(
                                onClick = onAddTransfer,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("add_transfer_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.addButton, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            uiState.transfers.forEachIndexed { idx, transfer ->
                                key(transfer.id) {
                                    TransferItemCard(
                                        transfer = transfer,
                                        index = idx,
                                        canDelete = uiState.transfers.size > 1,
                                        labelInput = getTransferLabelInput(transfer),
                                        baseInput = getTransferBaseInput(transfer),
                                        pctInput = getTransferPctInput(transfer),
                                        onLabelChange = { onTransferLabelChange(transfer, it) },
                                        onBaseChange = { onTransferBaseChange(transfer, it) },
                                        onPctChange = { onTransferPctChange(transfer, it) },
                                        onRemove = { onRemoveTransfer(transfer.id) }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.chargedClientLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "$${formatMoney(b.totalTransferWithPct)}",
                                    style = monoNumericStyle(fontSizeSp = 13, fontWeight = FontWeight.Bold),
                                    color = colors.surplus,
                                    modifier = Modifier.testTag("transfer_with_pct_display")
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = if (strings.languageCode == "en") "Cash deducted:" else "Resta en caja:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "-$${formatMoney(b.totalTransferBase)}",
                                    style = monoNumericStyle(fontSizeSp = 13, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("transfer_deducted_display")
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Administrador (se rebaja de la venta total)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = strings.adminTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.amountLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                PosTextField(
                                    value = b.adminAmountInput,
                                    onValueChange = onAdminAmountChange,
                                    placeholder = "0.00",
                                    keyboardType = KeyboardType.Decimal,
                                    textStyle = monoNumericStyle(fontSizeSp = 14, fontWeight = FontWeight.Bold),
                                    modifier = Modifier.testTag("admin_amount_input")
                                )
                            }
                            Column(modifier = Modifier.weight(1.3f)) {
                                Text(
                                    text = strings.noteOptionalLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                PosTextField(
                                    value = b.adminNoteInput,
                                    onValueChange = onAdminNoteChange,
                                    placeholder = strings.notePlaceholder,
                                    keyboardType = KeyboardType.Text,
                                    textStyle = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.testTag("admin_note_input")
                                )
                            }
                        }
                        if (b.adminAmount > 0.0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Text(
                                    text = "${strings.subtractFromSalesPrefix} -$${formatMoney(b.adminAmount)}",
                                    style = monoNumericStyle(fontSizeSp = 13, fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Rebajar (se rebaja de la venta total)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = strings.rebateTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.amountLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                PosTextField(
                                    value = b.rebateAmountInput,
                                    onValueChange = onRebateAmountChange,
                                    placeholder = "0.00",
                                    keyboardType = KeyboardType.Decimal,
                                    textStyle = monoNumericStyle(fontSizeSp = 14, fontWeight = FontWeight.Bold),
                                    modifier = Modifier.testTag("rebate_amount_input")
                                )
                            }
                            Column(modifier = Modifier.weight(1.3f)) {
                                Text(
                                    text = strings.noteOptionalLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                PosTextField(
                                    value = b.rebateNoteInput,
                                    onValueChange = onRebateNoteChange,
                                    placeholder = strings.reasonPlaceholder,
                                    keyboardType = KeyboardType.Text,
                                    textStyle = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.testTag("rebate_note_input")
                                )
                            }
                        }
                        if (b.rebateAmount > 0.0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Text(
                                    text = "${strings.subtractFromSalesPrefix} -$${formatMoney(b.rebateAmount)}",
                                    style = monoNumericStyle(fontSizeSp = 13, fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Más conceptos para restar (en la misma ventana)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.extrasTitle(uiState.extraDeductions.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            PosSubtleButton(
                                onClick = onAddExtraDeduction,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("add_extra_deduction_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.addButton, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        if (uiState.extraDeductions.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                uiState.extraDeductions.forEachIndexed { idx, deduction ->
                                    key(deduction.id) {
                                        ExtraDeductionRow(
                                            index = idx,
                                            conceptInput = getExtraDeductionConceptInput(deduction),
                                            amountInput = getExtraDeductionAmountInput(deduction),
                                            onConceptChange = { onExtraDeductionConceptChange(deduction, it) },
                                            onAmountChange = { onExtraDeductionAmountChange(deduction, it) },
                                            onRemove = { onRemoveExtraDeduction(deduction.id) }
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Text(
                                    text = "${strings.totalOthersPrefix} -$${formatMoney(b.totalExtraDeductions)}",
                                    style = monoNumericStyle(fontSizeSp = 13, fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("extra_deductions_total_display")
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.totalDeductionsLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "-$${formatMoney(b.totalExpenses)}",
                        style = monoNumericStyle(fontSizeSp = 15),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.netExpectedLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$${formatMoney(b.netExpected)}",
                        style = monoNumericStyle(fontSizeSp = 19, fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("net_expected_display")
                    )
                }
            }
        }

        // 3. CONTEO DE BILLETES
        item {
            PosCard {
                PosSectionTitle(
                    title = strings.sectionBillCount,
                    trailing = {
                        PosSubtleButton(
                            onClick = onAddDenominationAtStart,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_denomination_button")
                        ) {
                            Text("+ ${strings.addValueButton}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.denominations.forEachIndexed { idx, denom ->
                        key(denom.id) {
                            DenominationRow(
                                denomination = denom,
                                index = idx,
                                valueInput = getDenominationValueInput(denom),
                                countInput = getDenominationCountInput(denom),
                                onValueChange = { onDenominationValueChange(denom, it) },
                                onCountChange = { onDenominationCountChange(denom, it) },
                                onRemove = { onRemoveDenomination(denom.id) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.totalCountedLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$${formatMoney(b.totalCounted)}",
                        style = monoNumericStyle(fontSizeSp = 19, fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("cash_counted_total_display")
                    )
                }
            }
        }

        // 4. COMPARACIÓN FINAL
        item {
            val (accentColor, statusTitle, diffDisplay) = when (b.status) {
                ReconciliationStatus.BALANCED -> Triple(colors.success, strings.statusBalanced, "$0.00")
                ReconciliationStatus.SURPLUS -> Triple(colors.surplus, strings.statusSurplusPrefix.trimEnd(':'), "+$${formatMoney(abs(b.difference))}")
                ReconciliationStatus.DEFICIT -> Triple(colors.deficit, strings.statusDeficitPrefix.trimEnd(':'), "-$${formatMoney(abs(b.difference))}")
            }

            PosCard(
                borderColor = accentColor,
                contentPadding = PaddingValues(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reconciliation_box"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = accentColor
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = diffDisplay,
                        style = monoNumericStyle(fontSizeSp = 24, fontWeight = FontWeight.ExtraBold),
                        color = accentColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${strings.expectedLabel} $${formatMoney(b.netExpected)} | ${strings.countedLabel} $${formatMoney(b.totalCounted)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 5. ENVIAR POR WHATSAPP
        item {
            PosWhatsAppButton(
                onClick = onShareWhatsApp,
                modifier = Modifier.testTag("share_breakdown_whatsapp_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.shareWhatsApp, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun SalaryModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) {
        MaterialTheme.posColors.cyan.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (selected) {
        MaterialTheme.posColors.cyan
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val textColor = if (selected) {
        MaterialTheme.posColors.cyan
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(bgColor)
                .border(1.dp, borderColor, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TransferItemCard(
    transfer: TransferEntity,
    index: Int,
    canDelete: Boolean,
    labelInput: String,
    baseInput: String,
    pctInput: String,
    onLabelChange: (String) -> Unit,
    onBaseChange: (String) -> Unit,
    onPctChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    val colors = MaterialTheme.posColors
    val strings = MaterialTheme.appStrings
    val baseVal = baseInput.toDoubleOrNull() ?: transfer.baseAmount
    val pctVal = pctInput.toDoubleOrNull() ?: transfer.pct
    val withPct = baseVal + (baseVal * (pctVal / 100.0))

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PosTextField(
                    value = labelInput,
                    onValueChange = onLabelChange,
                    placeholder = strings.transferDescPlaceholder,
                    keyboardType = KeyboardType.Text,
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("transfer_label_input_$index")
                )
                if (canDelete) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, colors.dangerBorder, RoundedCornerShape(6.dp))
                            .testTag("transfer_delete_button_$index")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_delete_transfer),
                            tint = colors.deficit,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1.2f)) {
                    Text(
                        text = strings.transferBaseLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                    PosTextField(
                        value = baseInput,
                        onValueChange = onBaseChange,
                        placeholder = "0.00",
                        keyboardType = KeyboardType.Decimal,
                        textStyle = monoNumericStyle(fontSizeSp = 14),
                        modifier = Modifier.testTag("expense_transfer_base_input_$index")
                    )
                }
                Text(
                    text = "+",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.transferPctLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                    PosTextField(
                        value = pctInput,
                        onValueChange = onPctChange,
                        placeholder = "0",
                        keyboardType = KeyboardType.Decimal,
                        textStyle = monoNumericStyle(fontSizeSp = 14),
                        modifier = Modifier.testTag("expense_transfer_pct_input_$index")
                    )
                }
            }

            if (baseVal > 0.0 || pctVal > 0.0) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${strings.chargedClientLabel} $${formatMoney(withPct)}",
                        style = monoNumericStyle(fontSizeSp = 12, fontWeight = FontWeight.Medium),
                        color = colors.surplus
                    )
                    Text(
                        text = "-$${formatMoney(baseVal)}",
                        style = monoNumericStyle(fontSizeSp = 12, fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtraDeductionRow(
    index: Int,
    conceptInput: String,
    amountInput: String,
    onConceptChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    val colors = MaterialTheme.posColors
    val strings = MaterialTheme.appStrings
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PosTextField(
            value = conceptInput,
            onValueChange = onConceptChange,
            placeholder = strings.conceptPlaceholder,
            keyboardType = KeyboardType.Text,
            textStyle = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1.4f)
                .testTag("extra_deduction_concept_input_$index")
        )
        PosTextField(
            value = amountInput,
            onValueChange = onAmountChange,
            placeholder = "0.00",
            keyboardType = KeyboardType.Decimal,
            textAlign = TextAlign.End,
            textStyle = monoNumericStyle(fontSizeSp = 14, fontWeight = FontWeight.Bold),
            modifier = Modifier
                .weight(0.95f)
                .testTag("extra_deduction_amount_input_$index")
        )
        IconButton(
            onClick = onRemove,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, colors.dangerBorder, RoundedCornerShape(6.dp))
                .testTag("extra_deduction_delete_button_$index")
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cd_delete_extra_deduction),
                tint = colors.deficit,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun DenominationRow(
    denomination: DenominationEntity,
    index: Int,
    valueInput: String,
    countInput: String,
    onValueChange: (String) -> Unit,
    onCountChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    val colors = MaterialTheme.posColors
    val strings = MaterialTheme.appStrings
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PosTextField(
            value = valueInput,
            onValueChange = onValueChange,
            placeholder = strings.denomValuePlaceholder,
            keyboardType = KeyboardType.Decimal,
            textStyle = monoNumericStyle(fontSizeSp = 14, fontWeight = FontWeight.Bold),
            modifier = Modifier
                .weight(1.1f)
                .testTag("denom_value_input_$index")
        )
        PosTextField(
            value = countInput,
            onValueChange = onCountChange,
            placeholder = strings.denomCountPlaceholder,
            keyboardType = KeyboardType.Number,
            textAlign = TextAlign.Center,
            textStyle = monoNumericStyle(fontSizeSp = 14),
            modifier = Modifier
                .weight(0.95f)
                .testTag("denom_count_input_$index")
        )
        Text(
            text = "$${formatMoney(denomination.value * denomination.count)}",
            style = monoNumericStyle(fontSizeSp = 14, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.2f)
        )
        IconButton(
            onClick = onRemove,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, colors.dangerBorder, RoundedCornerShape(6.dp))
                .testTag("denom_delete_button_$index")
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cd_delete_denomination),
                tint = colors.deficit,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
