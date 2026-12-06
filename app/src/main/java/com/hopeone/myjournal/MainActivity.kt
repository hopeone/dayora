package com.hopeone.myjournal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.hopeone.myjournal.ui.JournalApp
import com.hopeone.myjournal.google.GoogleConnectionViewModel
import com.hopeone.myjournal.ui.JournalViewModel
import com.hopeone.myjournal.ui.theme.DayoraTheme

class MainActivity : ComponentActivity() {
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
                    application, getString(R.string.google_web_client_id), (application as JournalApplication).repository,
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DayoraTheme {
                JournalApp(journalViewModel, googleConnectionViewModel, this)
            }
        }
    }

}
