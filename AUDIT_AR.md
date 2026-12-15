# مراجعة Dune — 10 ديسمبر 2026

## ما تم تعديله في هذه النسخة
- توحيد الهوية الظاهرة إلى Dune.
- توحيد `applicationId` إلى `com.nmakes.Dune`.
- تغيير اسم DataStore الداخلي إلى `dune_preferences`.
- استبدال صورة خلفية شاشة تسجيل الدخول بصورة رأسية أوضح بدقة 941×1672، مع تعديل تدرج أعلى الشاشة لتحسين وضوح الشعار والنص.
- تكبير شعار Dune في وضع الصوت ورسم خمس خطوط موجية متحركة فوق الشعار بدلاً من أعمدة Equalizer منفصلة.
- تحديث مسارات نماذج الصوت إلى Gemini 3.8، وتحديث TTS إلى `gemini-3.8-flash-lite-tts` مع `SpeechMetadata` وملف WAV.
- تحديث تعليمات إعداد Firebase لتوضيح معرّف الحزمة القديم ومسار البريد المحلي.

## مشاكل مؤكدة من فحص المصدر
1. **البريد الإلكتروني ليس Firebase Authentication بعد.** `signInWithEmail()` يغيّر حالة التطبيق محلياً ويحفظ البريد في DataStore. لا يوجد استدعاء `signInWithEmailAndPassword` أو `createUserWithEmailAndPassword` أو Email Link. زر البريد لا يثبت هوية المستخدم.
2. **ملف `app/google-services.json` غير موجود في الأرشيف.** هذا الملف مستثنى من Git عمداً. لذلك لا يمكن التحقق من مشروع Firebase الفعلي أو نجاح Google Sign-In وFirestore وFirebase AI Logic من هذه النسخة وحدها. إعداد Gradle يسمح بالمتابعة عند غيابه، لكن ذلك لا يعني أن خدمات Firebase ستعمل.
3. **قيم Firestore وApp Check في `firebase_applet_config.xml` ما زالت قيماً مرتبطة بمشروع AI Studio الأصلي.** يجب التأكد من أنها تطابق مشروع Firebase المقصود؛ وإلا قد تتجه الاتصالات إلى قاعدة بيانات أو مفتاح App Check غير صحيح.
4. **توليد الصور يتم الآن عبر Dune Image Engine (Cloudflare Workers AI) ولا يعتمد على Nano Banana أو خطة Blaze.**
5. **App Check في إصدار Release يعتمد على reCAPTCHA site key صحيح ومسجل في مشروع Firebase.** إذا كان المفتاح غير مطابق أو لم يُسجل التطبيق، فستُرفض طلبات Firebase AI Logic بعد فرض App Check.
6. **المحادثة الصوتية ليست Gemini Live ثنائية الاتجاه.** مسار الصوت الحالي يعتمد على Android SpeechRecognizer لتحويل صوت المستخدم إلى نص، ثم Gemini للرد النصي، ثم TTS للنطق. هذا تصميم متسلسل وليس بثاً صوتياً حياً من Gemini؛ كما أن توافر التعرف يعتمد على خدمات الكلام في الجهاز.
7. **التحقق من البناء غير مكتمل.** حاولت تشغيل `testDebugUnitTest` و`lintDebug`، لكن Gradle لم يستطع تنزيل Gradle 9.3.1 بسبب انقطاع الوصول إلى `services.gradle.org` (UnknownHostException). لذلك لا أزعم أن التعديلات اجتازت البناء أو الاختبارات.

## ملاحظات تحتاج اختباراً على جهاز حقيقي
- اختبار أذونات الميكروفون، توافر SpeechRecognizer، إيقاف الاستماع، واستئناف المحادثة بعد أخطاء التعرف.
- اختبار تشغيل WAV الناتج من TTS على أجهزة Android متعددة، مع fallback إلى Android TextToSpeech.
- قياس مزامنة خطوط الشعار مع الصوت: الخطوط تستجيب لمستوى صوت الميكروفون أثناء الاستماع، وتستخدم نبضاً مرئياً أثناء نطق Dune؛ لا توجد حالياً قراءة فعلية لمستوى PCM الخارج من TTS.
- اختبار Firebase Auth وApp Check وFirestore بقيم المشروع الحقيقي قبل اعتبار النسخة جاهزة للإصدار.

## لا تعتبر هذه النسخة إصداراً إنتاجياً موثقاً بعد
يجب أولاً توفير إعداد Firebase الصحيح وتشغيل البناء والاختبارات على بيئة متصلة، ثم إكمال مصادقة البريد الإلكتروني الحقيقية واختبار المسارات الصوتية والصور.


## تحديث (15 ديسمبر 2026)
- البند 1 (البريد المحلي) لم يعد صحيحاً: `EmailAuthController` يستخدم Firebase Auth فعلياً.
- Worker الصور صار يقرأ قاعدة Firestore المسماة (`FIRESTORE_DATABASE_ID`) بدل `(default)`، و`FIREBASE_PROJECT_ID=dune-b2643`.
- كود التحقق من JWT موحّد في `cloudflare-worker/shared/jwt.js` مع إعادة جلب المفاتيح عند تدويرها.
- بقي يدوياً: تسجيل تطبيق Firebase بالمعرّف `com.nmakes.Dune` واستبدال `google-services.json` (الحالي `com.nmakes.Dune`) وتقييد مفتاح API.
