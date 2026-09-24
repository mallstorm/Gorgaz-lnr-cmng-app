package app.gaslk.feature.service

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gaslk.core.designsystem.SectionCard
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ServiceScreen(onBack:()->Unit,onSessionEnded:()->Unit,vm:ServiceViewModel=hiltViewModel()){
    val state by vm.state.collectAsStateWithLifecycle(); val context=LocalContext.current
    LaunchedEffect(vm){vm.effects.collect{if(it is ServiceEffect.SessionExpired)onSessionEnded()}}
    Scaffold(topBar={TopAppBar(title={Text("Центр обслуживания")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.Outlined.ArrowBack,"Назад")}})}){padding->
        when(val s=state){
            ServiceUiState.Loading->Box(Modifier.fillMaxSize().padding(padding),contentAlignment=Alignment.Center){CircularProgressIndicator()}
            is ServiceUiState.Error->Box(Modifier.fillMaxSize().padding(padding),contentAlignment=Alignment.Center){Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){Text(s.message);Button(onClick=vm::retry){Text("Повторить")}}}
            is ServiceUiState.Content->LazyColumn(Modifier.fillMaxSize().padding(padding),contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                if(s.syncing)item{AssistChip(onClick={},leadingIcon={CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp)},label={Text("Обновляем данные из личного кабинета…")})}
                else if(s.offline)item{AssistChip(onClick={},leadingIcon={Icon(Icons.Outlined.CloudOff,null)},label={Text("Сохранённые данные")})}
                item{SectionCard{
                    Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Outlined.SupportAgent,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(10.dp));Text("Ваше подразделение",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)}
                    val c=s.data.serviceCenter
                    if(c==null) Text("Подразделение не найдено в ответе сервиса.") else {Text(c.name,style=MaterialTheme.typography.titleMedium); c.phones.forEach{phone->OutlinedButton(onClick={context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:"+phone.replace(Regex("[^+\\d]"),""))))}){Icon(Icons.Outlined.Call,"Позвонить");Spacer(Modifier.width(8.dp));Text(phone)}}}
                }}
                item{Text("История обращений",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold)}
                if(s.data.appeals.isEmpty()) item{SectionCard{Text("В личном кабинете нет доступных записей об обращениях или этот раздел пока пуст.")}}
                else items(s.data.appeals,key={"${it.number}-${it.date}-${it.status}"}){a->SectionCard{Row{Column(Modifier.weight(1f)){Text(a.date?.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))?:"Дата не указана",fontWeight=FontWeight.SemiBold);a.number?.let{Text("Обращение № $it",style=MaterialTheme.typography.bodySmall)}};a.status?.let{AssistChip(onClick={},label={Text(it.take(24))})}};a.topic?.let{Text(it)};a.accountNumber?.let{Text("ЛС ••••${it.takeLast(4)}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}}
                item{SectionCard{Icon(Icons.Outlined.Info,null,tint=MaterialTheme.colorScheme.primary);Text("Создание обращения",fontWeight=FontWeight.SemiBold);Text("Если официальный backend не предоставляет активную форму отправки обращения, приложение не имитирует её. Используйте телефон абонентского отдела.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
            }
        }
    }
}
