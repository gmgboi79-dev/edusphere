package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.core.UiState
import com.example.data.HomeworkItem
import com.example.data.NoticeCategory
import com.example.data.NoticePriority
import com.example.data.SchoolNotice
import com.example.data.UserAccount
import com.example.data.UserRole
import com.example.ui.theme.AmberOnWarningContainer
import com.example.ui.theme.AmberWarningContainer
import com.example.ui.theme.CrimsonAlertContainer
import com.example.ui.theme.CrimsonOnAlertContainer
import com.example.ui.theme.EmeraldOnSuccessContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.EmeraldSuccessContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchoolHubScreen(
    accountState: UiState<UserAccount?>,
    noticesState: UiState<List<SchoolNotice>>,
    noticeAcksState: UiState<Map<String, Boolean>>,
    homeworkState: UiState<List<HomeworkItem>>,
    homeworkProgressState: UiState<Map<String, Boolean>>,
    isBusy: Boolean,
    onAddNotice: (
        title: String,
        body: String,
        category: NoticeCategory,
        priority: NoticePriority
    ) -> Unit,
    onToggleNoticeAck: (String, Boolean) -> Unit,
    onAddHomework: (
        gradeClass: String,
        subject: String,
        title: String,
        description: String,
        dueDateLabel: String
    ) -> Unit,
    onToggleHomeworkDone: (String, Boolean) -> Unit,
    onAskAiTutor: (String) -> Unit
) {
    val account = (accountState as? UiState.Success)?.data
    val notices = (noticesState as? UiState.Success)?.data.orEmpty()
    val noticeAcks = (noticeAcksState as? UiState.Success)?.data.orEmpty()
    val homework = (homeworkState as? UiState.Success)?.data.orEmpty()
    val homeworkProgress = (homeworkProgressState as? UiState.Success)?.data.orEmpty()

    val canAuthorContent = account?.isStaff == true

    var selectedSubTab by remember { mutableIntStateOf(0) }
    var showCreateNotice by remember { mutableStateOf(false) }
    var showCreateHomework by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            if (canAuthorContent) {
                FloatingActionButton(
                    onClick = {
                        if (selectedSubTab == 0) showCreateNotice = true else showCreateHomework = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("school_hub_fab")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = if (selectedSubTab == 0) "Post Notice" else "Add Homework"
                    )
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
                        text = "Notices & Homework",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = if (canAuthorContent) {
                            "Publish campus announcements and assign class homework"
                        } else {
                            "View official announcements and track your assigned coursework"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = selectedSubTab == 0,
                            onClick = { selectedSubTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                        ) {
                            Text("Notices (${notices.size})")
                        }
                        SegmentedButton(
                            selected = selectedSubTab == 1,
                            onClick = { selectedSubTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                        ) {
                            Text("Homework (${homework.size})")
                        }
                    }
                }
            }

            if (selectedSubTab == 0) {
                if (notices.isEmpty()) {
                    item {
                        EmptyHubCard(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "No notices posted yet",
                            subtitle = if (canAuthorContent) {
                                "Tap + to publish an announcement for students and parents."
                            } else {
                                "Notices posted by teachers and administrators will appear here."
                            }
                        )
                    }
                } else {
                    items(notices, key = { it.id }) { notice ->
                        val acked = noticeAcks[notice.id] == true
                        NoticeCard(
                            notice = notice,
                            acknowledged = acked,
                            onToggleAck = { onToggleNoticeAck(notice.id, acked) },
                            onSummarizeWithAi = {
                                onAskAiTutor("Summarize this school notice and list key dates/actions:\nTitle: ${notice.title}\nDetails: ${notice.body}")
                            }
                        )
                    }
                }
            } else {
                if (homework.isEmpty()) {
                    item {
                        EmptyHubCard(
                            icon = Icons.AutoMirrored.Rounded.Assignment,
                            title = "No homework assigned yet",
                            subtitle = if (canAuthorContent) {
                                "Tap + to assign coursework with subject and due date."
                            } else {
                                "Assignments published by your teachers will appear here."
                            }
                        )
                    }
                } else {
                    items(homework, key = { it.id }) { hw ->
                        val completed = homeworkProgress[hw.id] == true
                        HomeworkCard(
                            item = hw,
                            completed = completed,
                            onToggleDone = { onToggleHomeworkDone(hw.id, completed) },
                            onAskAiTutor = {
                                onAskAiTutor("Help me understand and work through this ${hw.subject} homework step-by-step:\nTitle: ${hw.title}\nInstructions: ${hw.description}")
                            }
                        )
                    }
                }
            }
        }
    }

    if (showCreateNotice && canAuthorContent) {
        CreateNoticeSheet(
            isBusy = isBusy,
            onDismiss = { showCreateNotice = false },
            onSubmit = { title, body, cat, prio ->
                onAddNotice(title, body, cat, prio)
                showCreateNotice = false
            }
        )
    }

    if (showCreateHomework && canAuthorContent) {
        CreateHomeworkSheet(
            defaultClass = account?.assignedClasses?.firstOrNull() ?: account?.gradeClass ?: "Grade 10 • Section A",
            isBusy = isBusy,
            onDismiss = { showCreateHomework = false },
            onSubmit = { gradeClass, subj, title, desc, due ->
                onAddHomework(gradeClass, subj, title, desc, due)
                showCreateHomework = false
            }
        )
    }
}

@Composable
private fun NoticeCard(
    notice: SchoolNotice,
    acknowledged: Boolean,
    onToggleAck: () -> Unit,
    onSummarizeWithAi: () -> Unit
) {
    val prioBg = when (notice.parsedPriority) {
        NoticePriority.URGENT -> CrimsonAlertContainer
        NoticePriority.EVENT -> AmberWarningContainer
        NoticePriority.GENERAL -> MaterialTheme.colorScheme.primaryContainer
    }
    val prioFg = when (notice.parsedPriority) {
        NoticePriority.URGENT -> CrimsonOnAlertContainer
        NoticePriority.EVENT -> AmberOnWarningContainer
        NoticePriority.GENERAL -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = prioBg, shape = CircleShape) {
                        Text(
                            text = notice.parsedPriority.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = prioFg,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape
                    ) {
                        Text(
                            text = notice.parsedCategory.label,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                IconButton(onClick = onToggleAck) {
                    Icon(
                        imageVector = if (acknowledged) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (acknowledged) "Acknowledged" else "Mark acknowledged",
                        tint = if (acknowledged) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = notice.title,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = notice.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "By ${notice.authorName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onSummarizeWithAi,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("AI Summary", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun HomeworkCard(
    item: HomeworkItem,
    completed: Boolean,
    onToggleDone: () -> Unit,
    onAskAiTutor: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Checkbox(
                        checked = completed,
                        onCheckedChange = { onToggleDone() }
                    )
                    Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = item.subject,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Surface(
                                color = if (completed) EmeraldSuccessContainer else AmberWarningContainer,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = if (completed) "Submitted" else "Due: ${item.dueDateLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (completed) EmeraldOnSuccessContainer else AmberOnWarningContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            textDecoration = if (completed) TextDecoration.LineThrough else TextDecoration.None
                        )
                    }
                }
            }

            if (item.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp)
            ) {
                Text(
                    text = "${item.gradeClass} • ${item.teacherName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onAskAiTutor,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ask AI Tutor", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun EmptyHubCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateNoticeSheet(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, String, NoticeCategory, NoticePriority) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(NoticeCategory.ACADEMICS) }
    var priority by remember { mutableStateOf(NoticePriority.GENERAL) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Publish School Notice", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Headline") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Announcement Details") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Priority", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NoticePriority.entries.forEach { p ->
                    FilterChip(
                        selected = priority == p,
                        onClick = { priority = p },
                        label = { Text(p.label) }
                    )
                }
            }
            Text("Category", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(NoticeCategory.entries) { c ->
                    FilterChip(
                        selected = category == c,
                        onClick = { category = c },
                        label = { Text(c.label) }
                    )
                }
            }
            Button(
                onClick = { onSubmit(title, body, category, priority) },
                enabled = !isBusy && title.isNotBlank() && body.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Publish Notice")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateHomeworkSheet(
    defaultClass: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, String, String, String, String) -> Unit
) {
    var gradeClass by remember { mutableStateOf(defaultClass) }
    var subject by remember { mutableStateOf("Mathematics") }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("Tomorrow, 9:00 AM") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Add Homework Assignment", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = gradeClass,
                onValueChange = { gradeClass = it },
                label = { Text("Class / Section") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text("Subject") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Assignment Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Instructions") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = dueDate,
                onValueChange = { dueDate = it },
                label = { Text("Due Date") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { onSubmit(gradeClass, subject, title, description, dueDate) },
                enabled = !isBusy && gradeClass.isNotBlank() && subject.isNotBlank() && title.isNotBlank() && dueDate.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Save Homework")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
