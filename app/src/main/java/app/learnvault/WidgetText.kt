package app.learnvault

import android.content.Context
import java.util.Locale

/**
 * The words on the home-screen widget, in the language the learner chose on the "Your notes" page
 * (Store.lang). "Auto" follows the phone's own language. A language that is not in this table shows English.
 *
 * Order of every row: 0 Today, 1 Videos, 2 Reels, 3 Shorts, 4 Start learning (was "Start tracking"), 5 Stop, 6 line under Start ("Start learning and get your notes"),
 * 7 "turn on Accessibility" line, 8 line while listening, 9 line while counting reels (Android 9), 10 Ask your memory, 11 Link, 12 PDF (no longer shown), 13 Focus, 14 Good, 15 Medium, 16 Useless (the three counts, same words as the app).
 */
object WidgetText {
    private val EN = arrayOf("Today", "Videos", "Reels", "Shorts", "Start learning", "Stop", "Start learning and get your notes",
        "Turn on LearnVault in Accessibility to start", "● Listening · notes are being made", "● Counting reels and shorts", "Ask your memory", "Link", "PDF", "Focus", "Good", "Medium", "Useless")

    private val T: Map<String, Array<String>> = mapOf(
        "English" to EN,
        "Hindi" to arrayOf("आज", "वीडियो", "रील्स", "शॉर्ट्स", "सीखना शुरू करें", "रोकें", "सीखना शुरू करें और अपने नोट्स पाएँ",
            "शुरू करने के लिए Accessibility में LearnVault चालू करें", "● सुन रहा है · नोट्स बन रहे हैं", "● रील्स और शॉर्ट्स गिन रहा है", "अपनी मेमोरी से पूछो", "लिंक", "PDF", "फोकस", "अच्छा", "मध्यम", "बेकार"),
        "Hinglish" to arrayOf("Aaj", "Videos", "Reels", "Shorts", "Seekhna shuru karo", "Roko", "Seekhna shuru karo aur apne notes paao",
            "Shuru karne ke liye Accessibility mein LearnVault on karo", "● Sun raha hai · notes ban rahe hain", "● Reels aur shorts gin raha hai", "Apni memory se pucho", "Link", "PDF", "Focus", "Accha", "Medium", "Bekaar"),
        "Marathi" to arrayOf("आज", "व्हिडिओ", "रील्स", "शॉर्ट्स", "शिकणे सुरू करा", "थांबवा", "शिकणे सुरू करा आणि तुमचे नोट्स मिळवा",
            "सुरू करण्यासाठी Accessibility मध्ये LearnVault चालू करा", "● ऐकत आहे · नोट्स तयार होत आहेत", "● रील्स आणि शॉर्ट्स मोजत आहे", "तुमच्या मेमरीला विचारा", "लिंक", "PDF", "फोकस", "चांगले", "मध्यम", "निरुपयोगी"),
        "Bengali" to arrayOf("আজ", "ভিডিও", "রিলস", "শর্টস", "শেখা শুরু করুন", "থামান", "শেখা শুরু করুন এবং আপনার নোট পান",
            "শুরু করতে Accessibility-তে LearnVault চালু করুন", "● শুনছে · নোট তৈরি হচ্ছে", "● রিলস ও শর্টস গুনছে", "আপনার মেমরিকে জিজ্ঞাসা করুন", "লিংক", "PDF", "ফোকাস", "ভালো", "মাঝারি", "অকেজো"),
        "Tamil" to arrayOf("இன்று", "வீடியோக்கள்", "ரீல்ஸ்", "ஷார்ட்ஸ்", "கற்றலைத் தொடங்கு", "நிறுத்து", "கற்றலைத் தொடங்கி குறிப்புகள் பெறுங்கள்",
            "தொடங்க Accessibility-ல் LearnVault-ஐ இயக்கவும்", "● கேட்கிறது · குறிப்புகள் உருவாகின்றன", "● ரீல்ஸ், ஷார்ட்ஸ் எண்ணுகிறது", "உங்கள் நினைவகத்தைக் கேளுங்கள்", "இணைப்பு", "PDF", "கவனம்", "நல்லது", "நடுத்தரம்", "பயனற்றது"),
        "Telugu" to arrayOf("ఈ రోజు", "వీడియోలు", "రీల్స్", "షార్ట్స్", "నేర్చుకోవడం మొదలుపెట్టు", "ఆపు", "నేర్చుకోవడం మొదలుపెట్టి మీ నోట్స్ పొందండి",
            "ప్రారంభించడానికి Accessibility లో LearnVault ఆన్ చేయండి", "● వింటోంది · నోట్స్ తయారవుతున్నాయి", "● రీల్స్, షార్ట్స్ లెక్కిస్తోంది", "మీ మెమరీని అడగండి", "లింక్", "PDF", "ఫోకస్", "మంచి", "మధ్యస్థం", "పనికిరాని"),
        "Gujarati" to arrayOf("આજે", "વિડિયો", "રીલ્સ", "શૉર્ટ્સ", "શીખવાનું શરૂ કરો", "રોકો", "શીખવાનું શરૂ કરો અને તમારી નોંધ મેળવો",
            "શરૂ કરવા Accessibility માં LearnVault ચાલુ કરો", "● સાંભળી રહ્યું છે · નોંધ બની રહી છે", "● રીલ્સ અને શૉર્ટ્સ ગણે છે", "તમારી મેમરીને પૂછો", "લિંક", "PDF", "ફોકસ", "સારું", "મધ્યમ", "નકામું"),
        "Kannada" to arrayOf("ಇಂದು", "ವೀಡಿಯೊಗಳು", "ರೀಲ್ಸ್", "ಶಾರ್ಟ್ಸ್", "ಕಲಿಕೆ ಪ್ರಾರಂಭಿಸಿ", "ನಿಲ್ಲಿಸಿ", "ಕಲಿಕೆ ಪ್ರಾರಂಭಿಸಿ ಮತ್ತು ನಿಮ್ಮ ನೋಟ್ಸ್ ಪಡೆಯಿರಿ",
            "ಪ್ರಾರಂಭಿಸಲು Accessibility ನಲ್ಲಿ LearnVault ಆನ್ ಮಾಡಿ", "● ಕೇಳುತ್ತಿದೆ · ನೋಟ್ಸ್ ತಯಾರಾಗುತ್ತಿವೆ", "● ರೀಲ್ಸ್, ಶಾರ್ಟ್ಸ್ ಎಣಿಸುತ್ತಿದೆ", "ನಿಮ್ಮ ಮೆಮೊರಿಯನ್ನು ಕೇಳಿ", "ಲಿಂಕ್", "PDF", "ಫೋಕಸ್", "ಒಳ್ಳೆಯದು", "ಮಧ್ಯಮ", "ನಿರುಪಯುಕ್ತ"),
        "Malayalam" to arrayOf("ഇന്ന്", "വീഡിയോകൾ", "റീൽസ്", "ഷോർട്ട്സ്", "പഠനം തുടങ്ങുക", "നിർത്തുക", "പഠനം തുടങ്ങി നോട്ടുകൾ നേടൂ",
            "തുടങ്ങാൻ Accessibility-യിൽ LearnVault ഓണാക്കുക", "● കേൾക്കുന്നു · നോട്ടുകൾ തയ്യാറാകുന്നു", "● റീൽസും ഷോർട്ട്സും എണ്ണുന്നു", "നിങ്ങളുടെ മെമ്മറിയോട് ചോദിക്കൂ", "ലിങ്ക്", "PDF", "ഫോക്കസ്", "നല്ലത്", "ഇടത്തരം", "ഉപയോഗശൂന്യം"),
        "Punjabi" to arrayOf("ਅੱਜ", "ਵੀਡੀਓ", "ਰੀਲਜ਼", "ਸ਼ਾਰਟਸ", "ਸਿੱਖਣਾ ਸ਼ੁਰੂ ਕਰੋ", "ਰੋਕੋ", "ਸਿੱਖਣਾ ਸ਼ੁਰੂ ਕਰੋ ਅਤੇ ਆਪਣੇ ਨੋਟਸ ਲਓ",
            "ਸ਼ੁਰੂ ਕਰਨ ਲਈ Accessibility ਵਿੱਚ LearnVault ਚਾਲੂ ਕਰੋ", "● ਸੁਣ ਰਿਹਾ ਹੈ · ਨੋਟਸ ਬਣ ਰਹੇ ਹਨ", "● ਰੀਲਜ਼ ਅਤੇ ਸ਼ਾਰਟਸ ਗਿਣ ਰਿਹਾ ਹੈ", "ਆਪਣੀ ਮੈਮੋਰੀ ਤੋਂ ਪੁੱਛੋ", "ਲਿੰਕ", "PDF", "ਫੋਕਸ", "ਚੰਗਾ", "ਦਰਮਿਆਨਾ", "ਬੇਕਾਰ"),
        "Urdu" to arrayOf("آج", "ویڈیوز", "ریلز", "شارٹس", "سیکھنا شروع کریں", "روکیں", "سیکھنا شروع کریں اور اپنے نوٹس حاصل کریں",
            "شروع کرنے کے لیے Accessibility میں LearnVault آن کریں", "● سن رہا ہے · نوٹس بن رہے ہیں", "● ریلز اور شارٹس گن رہا ہے", "اپنی میموری سے پوچھیں", "لنک", "PDF", "فوکس", "اچھا", "درمیانہ", "بیکار"),
        "Spanish" to arrayOf("Hoy", "Vídeos", "Reels", "Shorts", "Empezar a aprender", "Detener", "Empieza a aprender y obtén tus notas",
            "Activa LearnVault en Accesibilidad para empezar", "● Escuchando · se están creando notas", "● Contando reels y shorts", "Pregunta a tu memoria", "Enlace", "PDF", "Enfoque", "Bueno", "Medio", "Inútil"),
        "French" to arrayOf("Aujourd’hui", "Vidéos", "Reels", "Shorts", "Commencer à apprendre", "Arrêter", "Commencez à apprendre et obtenez vos notes",
            "Activez LearnVault dans Accessibilité pour commencer", "● À l’écoute · notes en cours de création", "● Comptage des reels et shorts", "Interroger ma mémoire", "Lien", "PDF", "Focus", "Bon", "Moyen", "Inutile"),
        "German" to arrayOf("Heute", "Videos", "Reels", "Shorts", "Lernen starten", "Stopp", "Lernen starten und Notizen erhalten",
            "Aktiviere LearnVault unter Bedienungshilfen, um zu starten", "● Hört zu · Notizen werden erstellt", "● Zählt Reels und Shorts", "Frag dein Gedächtnis", "Link", "PDF", "Fokus", "Gut", "Mittel", "Nutzlos"),
        "Portuguese" to arrayOf("Hoje", "Vídeos", "Reels", "Shorts", "Começar a aprender", "Parar", "Comece a aprender e receba suas notas",
            "Ative o LearnVault em Acessibilidade para começar", "● Ouvindo · notas sendo criadas", "● Contando reels e shorts", "Pergunte à sua memória", "Link", "PDF", "Foco", "Bom", "Médio", "Inútil"),
        "Arabic" to arrayOf("اليوم", "فيديوهات", "ريلز", "شورتس", "ابدأ التعلّم", "إيقاف", "ابدأ التعلّم واحصل على ملاحظاتك",
            "فعّل LearnVault في إمكانية الوصول للبدء", "● يستمع · يتم إنشاء الملاحظات", "● يعدّ الريلز والشورتس", "اسأل ذاكرتك", "رابط", "PDF", "التركيز", "جيد", "متوسط", "عديم الفائدة"),
        "Indonesian" to arrayOf("Hari ini", "Video", "Reels", "Shorts", "Mulai belajar", "Berhenti", "Mulai belajar dan dapatkan catatanmu",
            "Aktifkan LearnVault di Aksesibilitas untuk memulai", "● Mendengarkan · catatan sedang dibuat", "● Menghitung reels dan shorts", "Tanya memorimu", "Tautan", "PDF", "Fokus", "Bagus", "Sedang", "Sia-sia"),
        "Russian" to arrayOf("Сегодня", "Видео", "Reels", "Shorts", "Начать учиться", "Стоп", "Начните учиться и получайте заметки",
            "Включите LearnVault в Специальных возможностях, чтобы начать", "● Слушает · создаются заметки", "● Считает reels и shorts", "Спросить память", "Ссылка", "PDF", "Фокус", "Хорошо", "Средне", "Бесполезно"),
        "Japanese" to arrayOf("今日", "動画", "リール", "ショート", "学習を開始", "停止", "学習を開始してノートを作成",
            "開始するにはユーザー補助でLearnVaultをオンにしてください", "● 聞いています · ノート作成中", "● リールとショートを数えています", "メモリーに聞く", "リンク", "PDF", "集中", "良い", "普通", "無駄"),
        "Korean" to arrayOf("오늘", "동영상", "릴스", "쇼츠", "학습 시작", "중지", "학습을 시작하고 노트 만들기",
            "시작하려면 접근성에서 LearnVault를 켜세요", "● 듣는 중 · 노트 작성 중", "● 릴스와 쇼츠 세는 중", "내 기억에 물어보기", "링크", "PDF", "집중", "좋음", "보통", "쓸모없음"),
        "Chinese" to arrayOf("今天", "视频", "Reels", "Shorts", "开始学习", "停止", "开始学习，获取你的笔记",
            "请在无障碍中开启 LearnVault 以开始", "● 正在聆听 · 正在生成笔记", "● 正在统计 Reels 和 Shorts", "询问你的记忆", "链接", "PDF", "专注", "好", "一般", "无用"),
        "Turkish" to arrayOf("Bugün", "Videolar", "Reels", "Shorts", "Öğrenmeyi başlat", "Durdur", "Öğrenmeyi başlat ve notlarını al",
            "Başlamak için Erişilebilirlik’te LearnVault’u aç", "● Dinliyor · notlar hazırlanıyor", "● Reels ve shorts sayılıyor", "Hafızana sor", "Bağlantı", "PDF", "Odak", "İyi", "Orta", "Boşuna")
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
