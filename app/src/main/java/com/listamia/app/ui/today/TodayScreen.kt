package com.listamia.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.listamia.app.ui.theme.CardPaper
import com.listamia.app.ui.theme.MutedInk
import com.listamia.app.ui.theme.Paper
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(modifier: Modifier = Modifier) {
    val dayText = LocalDate.now().format(
        DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")),
    )

    Surface(modifier = modifier.fillMaxSize(), color = Paper) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "ЛИСТАМИЯ",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                fontSize = 14.sp,
            )
            Text(
                text = "Сегодня",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = dayText,
                color = MutedInk,
                style = MaterialTheme.typography.bodyMedium,
            )
            HorizontalDivider(color = MutedInk.copy(alpha = 0.25f))
            DaySection(
                title = "Приоритетные",
                placeholder = "Пока нет приоритетных задач",
            )
            DaySection(
                title = "Работа",
                placeholder = "Пока нет рабочих задач",
            )
            DaySection(
                title = "Личные",
                placeholder = "Пока нет личных задач",
            )
            DaySection(
                title = "Заметки дня",
                placeholder = "Здесь появится ваша заметка",
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DaySection(title: String, placeholder: String) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardPaper),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(PaddingValues(horizontal = 18.dp, vertical = 19.dp)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedInk,
            )
        }
    }
}
