package com.ai.equitas_mobile

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var txtSayHey: TextView
    private lateinit var txtListeningStatus: TextView
    private lateinit var btnTestVoice: Button

    private var textToSpeech: TextToSpeech? = null
    private lateinit var googleVoiceIntent: Intent

    // Quản lý luồng bằng các bước số nguyên (State Machine) để fix triệt để lỗi loạn luồng
    // Step 0: Đang ngủ, chờ gọi "Hey"
    // Step 1: Đã nghe "Hey", đang mở mic chờ lệnh tìm việc
    // Step 2: Đang xử lý lệnh chính và trả lời kết quả, khóa mic
    private var currentStep = 0

    // BỘ HỨNG KẾT QUẢ GIỌNG NÓI TỪ GOOGLE
    private val googleVoiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val matches = result.data!!.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            if (!matches.isNullOrEmpty()) {
                val userCommand = matches[0].lowercase(Locale.ROOT)

                txtSayHey.visibility = View.GONE
                txtListeningStatus.visibility = View.VISIBLE

                // --- LUỒNG BƯỚC 0: CHỜ ĐÁNH THỨC BẰNG CHỮ "HEY" ---
                if (currentStep == 0) {
                    if (userCommand.contains("hey") || userCommand.contains("hay") || userCommand.contains("ê")) {
                        currentStep = 1 // Chuyển sang bước chuẩn bị nhận lệnh chính
                        txtListeningStatus.text = "Bot: Vâng, tôi đây!"

                        // Đọc câu thoại dẫn dắt (Mã ID: CHAO_DONE)
                        textToSpeech?.speak("Vâng, tôi đây. Bạn cần tìm việc gì ạ?", TextToSpeech.QUEUE_FLUSH, null, "CHAO_DONE")
                    } else {
                        txtListeningStatus.text = "Hãy nói \"Hey\" để kích hoạt trợ lý."
                    }
                }
                // --- LUỒNG BƯỚC 1: NHẬN LỆNH CHÍNH (TÌM VIỆC LÀM) ---
                else if (currentStep == 1) {
                    currentStep = 2 // Khóa luồng ngay lập tức để tập trung nói kết quả, không mở lại mic nữa
                    txtListeningStatus.text = "Hệ thống ghi nhận: \"$userCommand\""

                    if (userCommand.contains("tìm việc") || userCommand.contains("việc làm")) {
                        val responseText = "Đã tìm thấy việc làm nhập liệu máy tính, mức lương sáu triệu đồng."
                        textToSpeech?.speak(responseText, TextToSpeech.QUEUE_FLUSH, null, "KET_QUA_DONE")
                    } else {
                        val responseText = "Hệ thống chưa hỗ trợ chức năng $userCommand. Trợ lý xin phép ngủ."
                        textToSpeech?.speak(responseText, TextToSpeech.QUEUE_FLUSH, null, "KET_QUA_DONE")
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        txtSayHey = findViewById(R.id.txtSayHey)
        txtListeningStatus = findViewById(R.id.txtListeningStatus)
        btnTestVoice = findViewById(R.id.btnTestVoice)

        googleVoiceIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Hãy nói gì đó...")
        }

        initVoiceAssistant()

        // NÚT BẤM THỦ CÔNG: Đóng vai trò kích hoạt gọi chữ "Hey" bằng tay để test
        btnTestVoice.text = "GỌI TRỢ LÝ (SAY HEY)"
        btnTestVoice.setOnClickListener {
            currentStep = 0 // Đưa về bước 0 để bắt đầu nhận chữ "Hey"
            googleVoiceLauncher.launch(googleVoiceIntent)
        }
    }

    private fun initVoiceAssistant() {
        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                textToSpeech?.setLanguage(Locale("vi", "VN"))

                // QUẢN LÝ VÒNG ĐỜI DỨT CÂU THOẠI CHUẨN ĐÉT
                textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}

                    override fun onDone(utteranceId: String?) {
                        // Kịch bản A: Nếu app vừa dứt câu "Vâng tôi đây...", TỰ ĐỘNG mở tiếp mic để nghe lệnh tìm việc
                        if (utteranceId == "CHAO_DONE") {
                            Handler(Looper.getMainLooper()).postDelayed({
                                googleVoiceLauncher.launch(googleVoiceIntent)
                            }, 300)
                        }

                        // Kịch bản B: Nếu app đã đọc xong KẾT QUẢ lương 6 triệu, đưa bot về trạng thái ngủ, CẤM mở lại mic!
                        if (utteranceId == "KET_QUA_DONE") {
                            currentStep = 0 // Trả về trạng thái chờ từ khóa cho lần sau
                            runOnUiThread {
                                txtListeningStatus.text = "Trợ lý đã hoàn thành lệnh và đi ngủ."
                            }
                        }
                    }

                    override fun onError(utteranceId: String?) {}
                })

                // Câu chào khởi động hệ thống khi mới bật app
                textToSpeech?.speak("Ứng dụng Equitas đã kích hoạt thành công.", TextToSpeech.QUEUE_FLUSH, null, "INIT_APP")
            }
        }
    }

    override fun onDestroy() {
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        super.onDestroy()
    }
}