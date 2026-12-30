@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class,androidx.compose.foundation.ExperimentalFoundationApi::class)
package cn.rixu.daily

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.time.*
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.io.File

@Composable private fun MissingDestination(){val s=ui;LaunchedEffect(Unit){s.tab("home");s.notify("入口已更新，请从首页打开")}}
@Composable fun PageHost(d:Dest){
    when(d.name){
        "home"->Today()
        "spoken"->SpeakSheet(d)
        "closeDay"->CloseDayPage(d)
        "rituals"->RitualPage(d)
        "routineDetail"->RoutineDetail(d)
        "task"->TaskDetail(d)
        "move","edit"->TaskEdit(d)
        "pending"->Pending(d)
        "plans"->Plans()
        "goal","goalEdit"->GoalDetail(d)
        "weekly"->Weekly(d)
        "journal","trash"->DiaryList(d.name=="trash")
        "entry"->DiaryEdit(d)
        "photo"->PhotoPage(d)
        "focus"->TimerPage(d)
        "note","notes"->NotePage(d)
        "search"->SearchPage()
        "backup"->Backups()
        "backupKey","auto"->WriteBackup(d.name=="auto")
        "restore"->Restore(d)
        "exchange"->Imports()
        "settings"->SettingsHome()
        "petPrefs"->PetPrefs()
        "schedule"->StudySchedule()
        "storage"->StoragePage()
        "about"->About()
        "remind"->ReminderPanel()
        "study"->StudyHome()
        "english","missed"->EnglishList(d)
        "lesson"->LessonPage(d)
        "clips"->ClipLanding(d)
        "clipTopic"->ClipTopic(d)
        "clipFind"->ClipSearch(d)
        "clipReview"->ClipReview(d)
        "clip"->ClipBook(d)
        "clipCredits"->ClipCredits()
        "voiceShelf"->VoiceShelf()
        "speech"->SpeechSettings()
        "dictionary","definition"->Dictionary(d)
        "word"->WordPage(d)
        "words"->Words()
        "review"->ReviewPage(d)
        "widget"->WidgetSettings()
        "world"->World()
        "meals"->EatDay(d)
        "trends"->Trends(d)
        "mealPrefs"->MealSettings()
        "recipes"->Recipes(d)
        "meal"->MealEditor(d)
        "assistant","assistantTools","mission","missionEdit","assistantRecipes","flowAdd","flowEdit","flowSave"->MissionPage(d)
        "kit"->PocketDesk()
        "ladder"->PlanBack()
        "zones"->TimeZones()
        "cleanText"->TidyText(d)
        "quickMath"->QuickMath()
        "calcNote"->CalcNote()
        "flows"->FlowIndex()
        "flowUse"->FlowUse(d)
        "quickAccess"->QuickAccess()
        "captureText"->CaptureText()
        "workStudio","workTools","workReport","workReview","workRun","workOutput","workFiles","workFolder","workPatch","workTasks","workRead","workExport"->OfficePage(d)
        "models","provider","binding","officeApi","chatApi","visionApi"->ModelsHome(d)
        "chat"->PetChat()
        "exam"->ExamHome()
        "sheets"->MySheets(d)
        "sheetPreview"->SheetReview()
        "sheetBook"->SheetBook(d)
        "drill"->DrillPage()
        "attempts","explain","pinnedQuiz"->AttemptPage(d)
        "mockHome"->MockHome()
        "trial"->TrialPage(d)
        "topics"->TopicPage(d)
        "pins"->Favorites(d)
        "mistakes"->MistakeList()
        "mistake"->MistakeEdit(d)
        "essays"->WritingList(d)
        "case"->WritingCase(d)
        "oldEssay"->OldEssay(d)
        "essay"->WritingPage(d)
        "resource"->StudyReader(d)
        "resourceEdit"->ResourceEdit(d)
        "resources"->Resources()
        else->MissingDestination()
    }
}
