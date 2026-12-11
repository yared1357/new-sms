package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SmsType
import com.example.data.TelebirrTransaction
import com.example.data.SortColumn
import com.example.data.SortDirection
import com.example.ui.SmsContentState
import com.example.ui.theme.LocalLedgerColors
import java.math.BigDecimal
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val COL_INDEX_WIDTH = 48.dp
private val COL_SENDER_WIDTH = 200.dp
private val COL_AMOUNT_WIDTH = 160.dp
private val COL_DATE_WIDTH = 130.dp
private val COL_TIME_WIDTH = 145.dp
private val COL_STATUS_WIDTH = 90.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsTableSection(
    contentState: SmsContentState,
    isRefreshing: Boolean,
    sortColumn: SortColumn,
    sortDirection: SortDirection,
    onRefresh: () -> Unit,
    onSortColumnClicked: (SortColumn) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 12.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp
    ) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            when (contentState) {
                is SmsContentState.Loading -> {
                    TableLoadingState()
                }

                is SmsContentState.Error -> {
                    TableErrorState(
                        errorMessage = contentState.message,
                        onRetry = onRefresh
                    )
                }

                is SmsContentState.Success -> {
                    if (contentState.allTransactions.isEmpty()) {
                        TableEmptyState(
                            icon = Icons.Rounded.Inbox,
                            title = stringResource(R.string.empty_transactions_title),
                            description = stringResource(R.string.empty_transactions_desc)
                        )
                    } else if (contentState.filteredTransactions.isEmpty()) {
                        TableEmptyState(
                            icon = Icons.Rounded.FilterListOff,
                            title = stringResource(R.string.empty_filter_title),
                            description = stringResource(R.string.empty_filter_desc)
                        )
                    } else {
                        StructuredSmsTable(
                            transactions = contentState.filteredTransactions,
                            sortColumn = sortColumn,
                            sortDirection = sortDirection,
                            onSortColumnClicked = onSortColumnClicked
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StructuredSmsTable(
    transactions: List<TelebirrTransaction>,
    sortColumn: SortColumn,
    sortDirection: SortDirection,
    onSortColumnClicked: (SortColumn) -> Unit
) {
    val horizontalScrollState = rememberScrollState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useExpandedLayout = this.maxWidth >= 780.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Sticky Header Row
            SmsTableHeaderRow(
                useExpandedLayout = useExpandedLayout,
                horizontalScrollState = horizontalScrollState,
                sortColumn = sortColumn,
                sortDirection = sortDirection,
                onSortColumnClicked = onSortColumnClicked
            )

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline
            )

            // Virtualized Table Rows
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("sms_table_list"),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                itemsIndexed(
                    items = transactions,
                    key = { _, item -> item.smsId }
                ) { index, message ->
                    TransactionTableDataRow(
                        rowIndex = index + 1,
                        transaction = message,
                        useExpandedLayout = useExpandedLayout,
                        horizontalScrollState = horizontalScrollState
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SmsTableHeaderRow(
    useExpandedLayout: Boolean,
    horizontalScrollState: ScrollState,
    sortColumn: SortColumn,
    sortDirection: SortDirection,
    onSortColumnClicked: (SortColumn) -> Unit
) {
    val headerBg = LocalLedgerColors.current.tableHeaderBackground
    val dividerColor = MaterialTheme.colorScheme.outlineVariant

    val rowModifier = if (useExpandedLayout) {
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(headerBg)
    } else {
        Modifier
            .fillMaxWidth()
            .horizontalScroll(horizontalScrollState)
            .height(IntrinsicSize.Min)
            .background(headerBg)
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SortableHeaderCell(
            label = stringResource(R.string.col_index),
            column = SortColumn.INDEX,
            activeSortColumn = sortColumn,
            sortDirection = sortDirection,
            onClick = { onSortColumnClicked(SortColumn.INDEX) },
            modifier = Modifier
                .width(COL_INDEX_WIDTH)
                .testTag("header_index")
        )
        CellVerticalDivider(dividerColor)

        SortableHeaderCell(
            label = stringResource(R.string.col_sender),
            column = SortColumn.SENDER,
            activeSortColumn = sortColumn,
            sortDirection = sortDirection,
            onClick = { onSortColumnClicked(SortColumn.SENDER) },
            modifier = (if (useExpandedLayout) Modifier.weight(0.24f) else Modifier.width(COL_SENDER_WIDTH))
                .testTag("header_sender")
        )
        CellVerticalDivider(dividerColor)

        SortableHeaderCell(
            label = stringResource(R.string.col_amount),
            column = SortColumn.AMOUNT,
            activeSortColumn = sortColumn,
            sortDirection = sortDirection,
            onClick = { onSortColumnClicked(SortColumn.AMOUNT) },
            modifier = (if (useExpandedLayout) Modifier.weight(0.34f) else Modifier.width(COL_AMOUNT_WIDTH))
                .testTag("header_amount")
        )
        CellVerticalDivider(dividerColor)

        SortableHeaderCell(
            label = stringResource(R.string.col_date),
            column = SortColumn.DATE,
            activeSortColumn = sortColumn,
            sortDirection = sortDirection,
            onClick = { onSortColumnClicked(SortColumn.DATE) },
            modifier = (if (useExpandedLayout) Modifier.weight(0.28f) else Modifier.width(COL_DATE_WIDTH))
                .testTag("header_date")
        )
        CellVerticalDivider(dividerColor)

        SortableHeaderCell(
            label = stringResource(R.string.col_time),
            column = SortColumn.TIME,
            activeSortColumn = sortColumn,
            sortDirection = sortDirection,
            onClick = { onSortColumnClicked(SortColumn.TIME) },
            modifier = (if (useExpandedLayout) Modifier.weight(0.20f) else Modifier.width(COL_TIME_WIDTH))
                .testTag("header_time")
        )
        CellVerticalDivider(dividerColor)

        SortableHeaderCell(
            label = stringResource(R.string.col_status),
            column = SortColumn.STATUS,
            activeSortColumn = sortColumn,
            sortDirection = sortDirection,
            onClick = { onSortColumnClicked(SortColumn.STATUS) },
            modifier = (if (useExpandedLayout) Modifier.weight(0.16f) else Modifier.width(COL_STATUS_WIDTH))
                .testTag("header_status")
        )
    }
}

@Composable
private fun SortableHeaderCell(
    label: String,
    column: SortColumn,
    activeSortColumn: SortColumn,
    sortDirection: SortDirection,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = activeSortColumn == column
    Row(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = if (isActive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (isActive) {
            Icon(
                imageVector = if (sortDirection == SortDirection.ASC) {
                    Icons.Rounded.ArrowUpward
                } else {
                    Icons.Rounded.ArrowDownward
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun TransactionTableDataRow(
    rowIndex: Int,
    transaction: TelebirrTransaction,
    useExpandedLayout: Boolean,
    horizontalScrollState: ScrollState
) {
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    val rowBackground = if (rowIndex % 2 == 0) {
        LocalLedgerColors.current.zebraRowBackground
    } else MaterialTheme.colorScheme.surface

    val rowModifier = if (useExpandedLayout) {
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(rowBackground)
            .testTag("transaction_row_${transaction.smsId}")
    } else {
        Modifier
            .fillMaxWidth()
            .horizontalScroll(horizontalScrollState)
            .height(IntrinsicSize.Min)
            .background(rowBackground)
            .testTag("transaction_row_${transaction.smsId}")
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.Top
    ) {
        // Sequence number
        Row(
            modifier = Modifier
                .width(COL_INDEX_WIDTH)
                .fillMaxHeight()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "#${rowIndex}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        CellVerticalDivider(dividerColor)

        // Sender name parsed from the accepted transaction body.
        Box(
            modifier = (if (useExpandedLayout) Modifier.weight(0.24f) else Modifier.width(COL_SENDER_WIDTH))
                .fillMaxHeight()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = transaction.senderName,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        CellVerticalDivider(dividerColor)

        // Amount is stored as minor currency units to avoid floating-point rounding.
        Box(
            modifier = (if (useExpandedLayout) Modifier.weight(0.34f) else Modifier.width(COL_AMOUNT_WIDTH))
                .fillMaxHeight()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = formatAmount(transaction.amountMinorUnits),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        CellVerticalDivider(dividerColor)

        // Date
        Box(
            modifier = (if (useExpandedLayout) Modifier.weight(0.16f) else Modifier.width(COL_DATE_WIDTH))
                .fillMaxHeight()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = formatTableTimestamp(transaction.timestampMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        CellVerticalDivider(dividerColor)

        // Transaction time parsed from the SMS timestamp.
        Box(
            modifier = (if (useExpandedLayout) Modifier.weight(0.20f) else Modifier.width(COL_TIME_WIDTH))
                .fillMaxHeight()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = formatTableTransactionTime(transaction.timestampMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        CellVerticalDivider(dividerColor)

        // NEW status applies only to first-seen IDs delivered by the ContentObserver.
        Box(
            modifier = (if (useExpandedLayout) Modifier.weight(0.18f) else Modifier.width(COL_STATUS_WIDTH))
                .fillMaxHeight()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            val isNew = transaction.isNew
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isNew) Color(0xFFE7F4EA) else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = stringResource(if (isNew) R.string.transaction_status_new else R.string.transaction_status_old),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isNew) Color(0xFF1F6B36) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun SmsTypeBadge(type: SmsType) {
    val ledgerColors = LocalLedgerColors.current
    val (labelRes, bg, fg) = when (type) {
        SmsType.INBOX -> Triple(
            R.string.type_inbox,
            ledgerColors.inboxBadgeBackground,
            ledgerColors.inboxBadgeForeground
        )

        SmsType.SENT -> Triple(
            R.string.type_sent,
            ledgerColors.sentBadgeBackground,
            ledgerColors.sentBadgeForeground
        )

        SmsType.DRAFT -> Triple(
            R.string.type_draft,
            ledgerColors.draftBadgeBackground,
            ledgerColors.draftBadgeForeground
        )

        SmsType.OUTBOX -> Triple(
            R.string.type_outbox,
            ledgerColors.draftBadgeBackground,
            ledgerColors.draftBadgeForeground
        )

        SmsType.OTHER -> Triple(
            R.string.type_other,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun CellVerticalDivider(color: Color) {
    VerticalDivider(
        thickness = 1.dp,
        color = color,
        modifier = Modifier.fillMaxHeight()
    )
}

@Composable
private fun TableLoadingState() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
            Text(
                text = stringResource(R.string.loading_messages),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TableEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TableErrorState(
    errorMessage: String,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = stringResource(R.string.error_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onRetry,
                modifier = Modifier.testTag("retry_button")
            ) {
                Text(stringResource(R.string.retry_button))
            }
        }
    }
}

fun formatTableTimestamp(millis: Long): String {
    if (millis <= 0L) return "—"
    val formatter = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    return formatter.format(Date(millis))
}

fun formatTableTransactionTime(millis: Long): String {
    if (millis <= 0L) return "—"
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    return formatter.format(Date(millis))
}

private fun formatAmount(amountMinorUnits: Long): String {
    val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    return formatter.format(BigDecimal.valueOf(amountMinorUnits, 2))
}
