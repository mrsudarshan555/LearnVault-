package app.learnvault

import android.content.Context
import java.util.Locale

/**
 * The words on the home-screen widget, in the language the learner chose on the "Your notes" page
 * (Store.lang). "Auto" follows the phone's own language. A language that is not in this table shows English.
 *
 * Order of every row: 0 Today, 1 Videos, 2 Reels, 3 Shorts, 4 Start tracking, 5 Stop, 6 line under Start,
 * 7 "turn on Accessibility" line, 8 line while listening, 9 line while counting reels (Android 9), 10 Ask your memory, 11 Link, 12 PDF.
 */
object WidgetText {
    private val EN = arrayOf("Today", "Videos", "Reels", "Shorts", "Start tracking", "Stop", "Start tracking to get your notes",
        "Turn on LearnVault in Accessibility to start", "● Listening · notes are being made", "● Counting reels and shorts", "Ask your memory", "Link", "PDF")

    private val T: Map<String, Array<String>> = mapOf(
        "English" to EN,
        "Hindi" to arrayOf("आज", "वीडियो", "रील्स", "शॉर्ट्स", "ट्रैकिंग शुरू करें", "रोकें", "नोट्स पाने के लिए ट्रैकिंग शुरू करें",
            "शुरू करने के लिए Accessibility में LearnVault चालू करें", "● सुन रहा है · नोट्स बन रहे हैं", "● रील्स और शॉर्ट्स गिन रहा है", "अपनी मेमोरी से पूछो", "लिंक", "PDF"),
        "Hinglish" to arrayOf("Aaj", "Videos", "Reels", "Shorts", "Tracking shuru karo", "Roko", "Notes paane ke liye tracking shuru karo",
            "Shuru karne ke liye Accessibility mein LearnVault on karo", "● Sun raha hai · notes ban rahe hain", "● Reels aur shorts gin raha hai", "Apni memory se pucho", "Link", "PDF"),
        "Marathi" to arrayOf("आज", "व्हिडिओ", "रील्स", "शॉर्ट्स", "ट्रॅकिंग सुरू करा", "थांबवा", "नोट्स मिळवण्यासाठी ट्रॅकिंग सुरू करा",
            "सुरू करण्यासाठी Accessibility मध्ये LearnVault चालू करा", "● ऐकत आहे · नोट्स तयार होत आहेत", "● रील्स आणि शॉर्ट्स मोजत आहे", "तुमच्या मेमरीला विचारा", "लिंक", "PDF"),
        "Bengali" to arrayOf("আজ", "ভিডিও", "রিলস", "শর্টস", "ট্র্যাকিং শুরু করুন", "থামান", "নোট পেতে ট্র্যাকিং শুরু করুন",
            "শুরু করতে Accessibility-তে LearnVault চালু করুন", "● শুনছে · নোট তৈরি হচ্ছে", "● রিলস ও শর্টস গুনছে", "আপনার মেমরিকে জিজ্ঞাসা করুন", "লিংক", "PDF"),
        "Tamil" to arrayOf("இன்று", "வீடியோக்கள்", "ரீல்ஸ்", "ஷார்ட்ஸ்", "கண்காணிப்பைத் தொடங்கு", "நிறுத்து", "குறிப்புகள் பெற கண்காணிப்பைத் தொடங்கவும்",
            "தொடங்க Accessibility-ல் LearnVault-ஐ இயக்கவும்", "● கேட்கிறது · குறிப்புகள் உருவாகின்றன", "● ரீல்ஸ், ஷார்ட்ஸ் எண்ணுகிறது", "உங்கள் நினைவகத்தைக் கேளுங்கள்", "இணைப்பு", "PDF"),
        "Telugu" to arrayOf("ఈ రోజు", "వీడియోలు", "రీల్స్", "షార్ట్స్", "ట్రాకింగ్ మొదలుపెట్టు", "ఆపు", "నోట్స్ పొందడానికి ట్రాకింగ్ మొదలుపెట్టండి",
            "ప్రారంభించడానికి Accessibility లో LearnVault ఆన్ చేయండి", "● వింటోంది · నోట్స్ తయారవుతున్నాయి", "● రీల్స్, షార్ట్స్ లెక్కిస్తోంది", "మీ మెమరీని అడగండి", "లింక్", "PDF"),
        "Gujarati" to arrayOf("આજે", "વિડિયો", "રીલ્સ", "શૉર્ટ્સ", "ટ્રૅકિંગ શરૂ કરો", "રોકો", "નોંધ મેળવવા ટ્રૅકિંગ શરૂ કરો",
            "શરૂ કરવા Accessibility માં LearnVault ચાલુ કરો", "● સાંભળી રહ્યું છે · નોંધ બની રહી છે", "● રીલ્સ અને શૉર્ટ્સ ગણે છે", "તમારી મેમરીને પૂછો", "લિંક", "PDF"),
        "Kannada" to arrayOf("ಇಂದು", "ವೀಡಿಯೊಗಳು", "ರೀಲ್ಸ್", "ಶಾರ್ಟ್ಸ್", "ಟ್ರ್ಯಾಕಿಂಗ್ ಪ್ರಾರಂಭಿಸಿ", "ನಿಲ್ಲಿಸಿ", "ನೋಟ್ಸ್ ಪಡೆಯಲು ಟ್ರ್ಯಾಕಿಂಗ್ ಪ್ರಾರಂಭಿಸಿ",
            "ಪ್ರಾರಂಭಿಸಲು Accessibility ನಲ್ಲಿ LearnVault ಆನ್ ಮಾಡಿ", "● ಕೇಳುತ್ತಿದೆ · ನೋಟ್ಸ್ ತಯಾರಾಗುತ್ತಿವೆ", "● ರೀಲ್ಸ್, ಶಾರ್ಟ್ಸ್ ಎಣಿಸುತ್ತಿದೆ", "ನಿಮ್ಮ ಮೆಮೊರಿಯನ್ನು ಕೇಳಿ", "ಲಿಂಕ್", "PDF"),
        "Malayalam" to arrayOf("ഇന്ന്", "വീഡിയോകൾ", "റീൽസ്", "ഷോർട്ട്സ്", "ട്രാക്കിംഗ് തുടങ്ങുക", "നിർത്തുക", "നോട്ടുകൾ ലഭിക്കാൻ ട്രാക്കിംഗ് തുടങ്ങുക",
            "തുടങ്ങാൻ Accessibility-യിൽ LearnVault ഓണാക്കുക", "● കേൾക്കുന്നു · നോട്ടുകൾ തയ്യാറാകുന്നു", "● റീൽസും ഷോർട്ട്സും എണ്ണുന്നു", "നിങ്ങളുടെ മെമ്മറിയോട് ചോദിക്കൂ", "ലിങ്ക്", "PDF"),
        "Punjabi" to arrayOf("ਅੱਜ", "ਵੀਡੀਓ", "ਰੀਲਜ਼", "ਸ਼ਾਰਟਸ", "ਟ੍ਰੈਕਿੰਗ ਸ਼ੁਰੂ ਕਰੋ", "ਰੋਕੋ", "ਨੋਟਸ ਲੈਣ ਲਈ ਟ੍ਰੈਕਿੰਗ ਸ਼ੁਰੂ ਕਰੋ",
            "ਸ਼ੁਰੂ ਕਰਨ ਲਈ Accessibility ਵਿੱਚ LearnVault ਚਾਲੂ ਕਰੋ", "● ਸੁਣ ਰਿਹਾ ਹੈ · ਨੋਟਸ ਬਣ ਰਹੇ ਹਨ", "● ਰੀਲਜ਼ ਅਤੇ ਸ਼ਾਰਟਸ ਗਿਣ ਰਿਹਾ ਹੈ", "ਆਪਣੀ ਮੈਮੋਰੀ ਤੋਂ ਪੁੱਛੋ", "ਲਿੰਕ", "PDF"),
        "Urdu" to arrayOf("آج", "ویڈیوز", "ریلز", "شارٹس", "ٹریکنگ شروع کریں", "روکیں", "نوٹس حاصل کرنے کے لیے ٹریکنگ شروع کریں",
            "شروع کرنے کے لیے Accessibility میں LearnVault آن کریں", "● سن رہا ہے · نوٹس بن رہے ہیں", "● ریلز اور شارٹس گن رہا ہے", "اپنی میموری سے پوچھیں", "لنک", "PDF"),
        "Spanish" to arrayOf("Hoy", "Vídeos", "Reels", "Shorts", "Iniciar seguimiento", "Detener", "Inicia el seguimiento para obtener tus notas",
            "Activa LearnVault en Accesibilidad para empezar", "● Escuchando · se están creando notas", "● Contando reels y shorts", "Pregunta a tu memoria", "Enlace", "PDF"),
        "French" to arrayOf("Aujourd’hui", "Vidéos", "Reels", "Shorts", "Démarrer le suivi", "Arrêter", "Démarrez le suivi pour obtenir vos notes",
            "Activez LearnVault dans Accessibilité pour commencer", "● À l’écoute · notes en cours de création", "● Comptage des reels et shorts", "Interroger ma mémoire", "Lien", "PDF"),
        "German" to arrayOf("Heute", "Videos", "Reels", "Shorts", "Tracking starten", "Stopp", "Starte das Tracking, um Notizen zu erhalten",
            "Aktiviere LearnVault unter Bedienungshilfen, um zu starten", "● Hört zu · Notizen werden erstellt", "● Zählt Reels und Shorts", "Frag dein Gedächtnis", "Link", "PDF"),
        "Portuguese" to arrayOf("Hoje", "Vídeos", "Reels", "Shorts", "Iniciar rastreamento", "Parar", "Inicie o rastreamento para receber suas notas",
            "Ative o LearnVault em Acessibilidade para começar", "● Ouvindo · notas sendo criadas", "● Contando reels e shorts", "Pergunte à sua memória", "Link", "PDF"),
        "Arabic" to arrayOf("اليوم", "فيديوهات", "ريلز", "شورتس", "بدء التتبع", "إيقاف", "ابدأ التتبع للحصول على ملاحظاتك",
            "فعّل LearnVault في إمكانية الوصول للبدء", "● يستمع · يتم إنشاء الملاحظات", "● يعدّ الريلز والشورتس", "اسأل ذاكرتك", "رابط", "PDF"),
        "Indonesian" to arrayOf("Hari ini", "Video", "Reels", "Shorts", "Mulai pelacakan", "Berhenti", "Mulai pelacakan untuk mendapatkan catatan",
            "Aktifkan LearnVault di Aksesibilitas untuk memulai", "● Mendengarkan · catatan sedang dibuat", "● Menghitung reels dan shorts", "Tanya memorimu", "Tautan", "PDF"),
        "Russian" to arrayOf("Сегодня", "Видео", "Reels", "Shorts", "Начать отслеживание", "Стоп", "Начните отслеживание, чтобы получать заметки",
            "Включите LearnVault в Специальных возможностях, чтобы начать", "● Слушает · создаются заметки", "● Считает reels и shorts", "Спросить память", "Ссылка", "PDF"),
        "Japanese" to arrayOf("今日", "動画", "リール", "ショート", "記録を開始", "停止", "記録を開始するとノートが作られます",
            "開始するにはユーザー補助でLearnVaultをオンにしてください", "● 聞いています · ノート作成中", "● リールとショートを数えています", "メモリーに聞く", "リンク", "PDF"),
        "Korean" to arrayOf("오늘", "동영상", "릴스", "쇼츠", "추적 시작", "중지", "추적을 시작하면 노트가 만들어져요",
            "시작하려면 접근성에서 LearnVault를 켜세요", "● 듣는 중 · 노트 작성 중", "● 릴스와 쇼츠 세는 중", "내 기억에 물어보기", "링크", "PDF"),
        "Chinese" to arrayOf("今天", "视频", "Reels", "Shorts", "开始跟踪", "停止", "开始跟踪即可获得笔记",
            "请在无障碍中开启 LearnVault 以开始", "● 正在聆听 · 正在生成笔记", "● 正在统计 Reels 和 Shorts", "询问你的记忆", "链接", "PDF"),
        "Turkish" to arrayOf("Bugün", "Videolar", "Reels", "Shorts", "Takibi başlat", "Durdur", "Notlarını almak için takibi başlat",
            "Başlamak için Erişilebilirlik’te LearnVault’u aç", "● Dinliyor · notlar hazırlanıyor", "● Reels ve shorts sayılıyor", "Hafızana sor", "Bağlantı", "PDF")
    )

    /** Phone language code -> the label used in the app's language list. */
    private val DEVICE = mapOf("hi" to "Hindi", "mr" to "Marathi", "bn" to "Bengali", "ta" to "Tamil", "te" to "Telugu", "gu" to "Gujarati",
        "kn" to "Kannada", "ml" to "Malayalam", "pa" to "Punjabi", "ur" to "Urdu", "es" to "Spanish", "fr" to "French", "de" to "German",
        "pt" to "Portuguese", "ar" to "Arabic", "id" to "Indonesian", "in" to "Indonesian", "ru" to "Russian", "ja" to "Japanese",
        "ko" to "Korean", "zh" to "Chinese", "tr" to "Turkish")

    fun get(ctx: Context): Array<String> {
        val chosen = try { Store(ctx).lang } catch (e: Throwable) { "Auto" }
        val label = if (chosen == "Auto" || chosen.isBlank()) (DEVICE[Locale.getDefault().language] ?: "English") else chosen
        return T[label] ?: EN
    }
}
