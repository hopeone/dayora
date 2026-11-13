package com.hopeone.myjournal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.hopeone.myjournal.ui.JournalApp
import com.hopeone.myjournal.google.GoogleConnectionViewModel
import com.hopeone.myjournal.ui.JournalViewModel
import com.hopeone.myjournal.ui.theme.MyjournalTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var syncPolling: Job? = null
    // Activity가 다시 생성되어도 선택 날짜와 작성 중인 내용을 ViewModel에서 이어받는다.
    private val journalViewModel by viewModels<JournalViewModel> {
        viewModelFactory {
            initializer { JournalViewModel((application as JournalApplication).repository) }
        }
    }
    private val googleConnectionViewModel by viewModels<GoogleConnectionViewModel> {
        viewModelFactory {
            initializer {
                GoogleConnectionViewModel(
                    application, getString(R.string.google_web_client_id), (application as JournalApplication).syncSchedule,
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyjournalTheme {
                JournalApp(journalViewModel, googleConnectionViewModel, this)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val sync = (application as JournalApplication).syncSchedule
        sync.onForeground()
        // 화면이 표시되는 동안만 짧은 주기로 다른 기기의 변경 확인을 요청한다.
        syncPolling = lifecycleScope.launch {
            while (true) {
                delay(120_000)
                sync.poll()
            }
        }
    }

    override fun onStop() {
        syncPolling?.cancel()
        syncPolling = null
        super.onStop()
    }
}
