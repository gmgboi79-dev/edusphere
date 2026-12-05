package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.ImageUtils
import com.example.core.UiState
import com.example.data.LostFoundCategory
import com.example.data.LostFoundItem
import com.example.data.LostFoundStatus
import com.example.data.LostFoundType
import com.example.data.UserAccount
import com.example.data.UserRole
import com.example.ui.theme.AmberOnWarningContainer
import com.example.ui.theme.AmberWarningContainer
import com.example.ui.theme.CrimsonAlertContainer
import com.example.ui.theme.CrimsonOnAlertContainer
import com.example.ui.theme.EmeraldOnSuccessContainer
import com.example.ui.theme.EmeraldSuccessContainer

private enum class LostFoundFilter(val label: String) {
    ALL("All"),
    LOST("Lost"),
    FOUND("Found"),
    CLAIMED("Claimed"),
    RETURNED("Returned")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LostFoundScreen(
    accountState: UiState<UserAccount?>,
    lostFoundState: UiState<List<LostFoundItem>>,
    isBusy: Boolean,
    onReportItem: (
        title: String,
        description: String,
        category: LostFoundCategory,
        location: String,
        itemType: LostFoundType,
        photoBase64: String?
    ) -> Unit,
    onClaimWithVerification: (itemId: String, claimedByName: String, verificationNote: String) -> Unit,
    onMarkReturned: (item: LostFoundItem, handoffNote: String) -> Unit,
    onDeleteItem: (LostFoundItem) -> Unit
) {
    val account = (accountState as? UiState.Success)?.data
    val allItems = (lostFoundState as? UiState.Success)?.data.orEmpty()

    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(LostFoundFilter.ALL) }
    var showReportSheet by remember { mutableStateOf(false) }
    var claimTarget by remember { mutableStateOf<LostFoundItem?>(null) }
    var returnTarget by remember { mutableStateOf<LostFoundItem?>(null) }

    val filteredItems = remember(allItems, searchQuery, activeFilter) {
        allItems.filter { item ->
            val matchesFilter = when (activeFilter) {
                LostFoundFilter.ALL -> true
                LostFoundFilter.LOST -> item.parsedStatus == LostFoundStatus.LOST
                LostFoundFilter.FOUND -> item.parsedStatus == LostFoundStatus.FOUND
                LostFoundFilter.CLAIMED -> item.parsedStatus == LostFoundStatus.CLAIMED
                LostFoundFilter.RETURNED -> item.parsedStatus == LostFoundStatus.RETURNED
            }
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.location.lowercase().contains(q) ||
                item.description.lowercase().contains(q) ||
                item.claimedByName.orEmpty().lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    Scaffold(
        floatingActionButton = {
            if (account?.isActive == true) {
                FloatingActionButton(
                    onClick = { showReportSheet = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("report_lost_found_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Report lost or found item")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Campus Lost & Found",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Track Lost, Found, Verified Claims, and Returned campus belongings",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search items, locations, or claimant...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LostFoundFilter.entries) { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("lf_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp)
                        ) {
                            AsyncImage(
                                model = R.drawable.img_lost_found_empty_1796450356968,
                                contentDescription = stringResource(R.string.cd_lost_found_empty),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "No matching items",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap the + button to report a lost item or log something found on campus.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredItems, key = { it.id }) { item ->
                    val canDelete = account?.parsedRole in setOf(UserRole.SUPER_ADMIN, UserRole.PRINCIPAL) ||
                        item.reporterUserId == account?.userId
                    val canMarkReturned = account?.isStaff == true || item.reporterUserId == account?.userId
                    LostFoundItemCard(
                        item = item,
                        canDelete = canDelete,
                        canMarkReturned = canMarkReturned,
                        onOpenClaim = { claimTarget = item },
                        onOpenReturn = { returnTarget = item },
                        onDelete = { onDeleteItem(item) }
                    )
                }
            }
        }
    }

    if (showReportSheet) {
        ReportLostFoundSheet(
            isBusy = isBusy,
            onDismiss = { showReportSheet = false },
            onSubmit = { title, desc, cat, loc, type, photoB64 ->
                onReportItem(title, desc, cat, loc, type, photoB64)
                showReportSheet = false
            }
        )
    }

    val verifyItem = claimTarget
    if (verifyItem != null) {
        var claimantName by remember(verifyItem) { mutableStateOf(account?.fullName ?: "") }
        var verificationNote by remember(verifyItem) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { claimTarget = null },
            title = { Text("Verify & Claim Item") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Item: ${verifyItem.title} (${verifyItem.location})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = claimantName,
                        onValueChange = { claimantName = it },
                        label = { Text("Claimant Full Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = verificationNote,
                        onValueChange = { verificationNote = it },
                        label = { Text("Verification Proof (ID / Identifying Mark) *") },
                        placeholder = { Text("e.g., Matched sticker & student ID card") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClaimWithVerification(verifyItem.id, claimantName, verificationNote)
                        claimTarget = null
                    },
                    enabled = !isBusy && claimantName.isNotBlank() && verificationNote.isNotBlank()
                ) {
                    Text("Verify & Claim")
                }
            },
            dismissButton = {
                TextButton(onClick = { claimTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    val retItem = returnTarget
    if (retItem != null) {
        var handoffNote by remember(retItem) { mutableStateOf(retItem.claimVerificationNote ?: "Handed over to verified owner") }
        AlertDialog(
            onDismissRequest = { returnTarget = null },
            title = { Text("Confirm Item Returned") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Confirm handoff of \"${retItem.title}\" to ${retItem.claimedByName ?: "owner"}.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = handoffNote,
                        onValueChange = { handoffNote = it },
                        label = { Text("Handoff / Desk Note") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onMarkReturned(retItem, handoffNote)
                        returnTarget = null
                    },
                    enabled = !isBusy
                ) {
                    Text("Confirm Returned")
                }
            },
            dismissButton = {
                TextButton(onClick = { returnTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LostFoundItemCard(
    item: LostFoundItem,
    canDelete: Boolean,
    canMarkReturned: Boolean,
    onOpenClaim: () -> Unit,
    onOpenReturn: () -> Unit,
    onDelete: () -> Unit
) {
    val decodedBitmap = remember(item.photoBase64) {
        ImageUtils.decodeBase64ToImageBitmap(item.photoBase64)
    }
    val status = item.parsedStatus

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (decodedBitmap != null) {
                Image(
                    bitmap = decodedBitmap,
                    contentDescription = stringResource(R.string.cd_item_photo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val typeBg = if (item.parsedType == LostFoundType.LOST) CrimsonAlertContainer else EmeraldSuccessContainer
                    val typeFg = if (item.parsedType == LostFoundType.LOST) CrimsonOnAlertContainer else EmeraldOnSuccessContainer
                    Surface(color = typeBg, shape = CircleShape) {
                        Text(
                            text = item.parsedType.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = typeFg,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    val statusBg = when (status) {
                        LostFoundStatus.RETURNED -> EmeraldSuccessContainer
                        LostFoundStatus.CLAIMED -> MaterialTheme.colorScheme.secondaryContainer
                        else -> AmberWarningContainer
                    }
                    val statusFg = when (status) {
                        LostFoundStatus.RETURNED -> EmeraldOnSuccessContainer
                        LostFoundStatus.CLAIMED -> MaterialTheme.colorScheme.onSecondaryContainer
                        else -> AmberOnWarningContainer
                    }
                    Surface(color = statusBg, shape = CircleShape) {
                        Text(
                            text = status.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusFg,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (canDelete) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete item",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Reported by ${item.reporterName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!item.claimedByName.isNullOrBlank() || !item.claimVerificationNote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = buildString {
                                if (!item.claimedByName.isNullOrBlank()) append("Claimant: ${item.claimedByName}")
                                if (!item.claimVerificationNote.isNullOrBlank()) append(" • ${item.claimVerificationNote}")
                                if (!item.verifiedByName.isNullOrBlank()) append(" (Verified by ${item.verifiedByName})")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${item.location} • ${item.parsedCategory.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when {
                    item.isActiveOpen -> {
                        OutlinedButton(
                            onClick = onOpenClaim,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verify & Claim", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    status == LostFoundStatus.CLAIMED && canMarkReturned -> {
                        Button(
                            onClick = onOpenReturn,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.AssignmentTurnedIn, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mark Returned", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportLostFoundSheet(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        description: String,
        category: LostFoundCategory,
        location: String,
        itemType: LostFoundType,
        photoBase64: String?
    ) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var itemType by remember { mutableStateOf(LostFoundType.LOST) }
    var category by remember { mutableStateOf(LostFoundCategory.OTHER) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Report Lost or Found Item",
                style = MaterialTheme.typography.titleLarge
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LostFoundType.entries.forEach { t ->
                    FilterChip(
                        selected = itemType == t,
                        onClick = { itemType = t },
                        label = { Text(t.label) }
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Item Name") },
                placeholder = { Text("e.g., Blue Hydro Flask") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Campus Location") },
                placeholder = { Text("e.g., Library 2nd Floor") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Details (Optional)") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Category", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LostFoundCategory.entries) { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) }
                    )
                }
            }

            if (pickedUri != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    AsyncImage(
                        model = pickedUri,
                        contentDescription = stringResource(R.string.cd_item_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (pickedUri == null) "Attach Photo (Photo Picker)" else "Change Photo")
            }

            Button(
                onClick = {
                    val photoB64 = pickedUri?.let { ImageUtils.compressBitmapToBase64(context, it) }
                    onSubmit(title, description, category, location, itemType, photoB64)
                },
                enabled = !isBusy && title.isNotBlank() && location.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("submit_lost_found_btn")
            ) {
                Text("Submit Report")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
