# ربط Dune بمشروع Firebase الخاص بك

> **مشروع Firebase الحالي:** `dune-b2643` (رقم المشروع `1037041583917`).
> **مهم:** كود JavaScript الخاص بالويب (`initializeApp` من gstatic مع `firebaseConfig` و`appId` الذي يحتوي `:web:`) **لا يُستخدم** في Dune لأنه تطبيق Android.
> تطبيق Android يحتاج تسجيل تطبيق **Android** منفصلاً داخل نفس المشروع ثم ملف `google-services.json` (الخطوة 1)، ولا يقرأ `apiKey` أو `appId` الخاصة بالويب.
> القيمتان `firestore_database_id` في `firebase_applet_config.xml` كانتا من مشروع AI Studio القديم؛ تم ضبط الأولى على `(default)` وتفريغ الثانية حتى تسجّل مفتاحاً جديداً من App Check.

## 1. تسجيل التطبيق
في Firebase Console > Project settings > Add app > Android:
- **Package name**: يجب أن يطابق `applicationId` في `app/build.gradle.kts`:
  `com.nmakes.Dune`.
  إن كان لديك تطبيق Android مسجّل في Firebase بالاسم القديم، فسجّل تطبيقاً جديداً بهذا الاسم ونزّل `google-services.json` جديداً،
  لأن الملف القديم لن يطابق الحزمة الجديدة وسيفشل البناء.
- أضف بصمتي **SHA-1 و SHA-256** لـ debug.keystore (انظر الخطوة 5) وللـ release إن وُجد.
- نزّل `google-services.json` وضعه في `app/` (الملف مُدرج في .gitignore عمداً).

## 2. Authentication
Authentication > Sign-in method > فعّل **Google**.
بعد إضافة `google-services.json` يولّد البلجن `default_web_client_id` تلقائياً.

**البريد الإلكتروني وكلمة المرور:** فعّل أيضاً **Email/Password** من Authentication > Sign-in method.
الزر في شاشة الدخول يستدعي الآن Firebase Auth مباشرة: `createUserWithEmailAndPassword` للتسجيل (مع إرسال رابط توثيق)،
و`signInWithEmailAndPassword` للدخول، و`sendPasswordResetEmail` لـ"نسيت كلمة المرور". لا توجد جلسة محلية؛ حالة الدخول مصدرها Firebase فقط.
- الحد الأدنى لكلمة المرور 8 أحرف عند التسجيل (وقد تفرض سياسة Firebase شروطاً أشد).
- الحسابات الجديدة تحتاج توثيق البريد قبل أن تتحقق خدمات الأمان والموافقة من الحساب؛ تظهر شاشة "وثّق بريدك" حتى يُفتح الرابط ويُضغط تحديث.
- يمكنك تخصيص قالب رسالتي التوثيق وإعادة التعيين من Authentication > Templates.
إن لم يظهر، افتح الملف وتأكد من وجود عنصر `oauth_client` من النوع 3. يظهر بعد إضافة SHA-1 وتفعيل Google.

## 3. Firestore
- أنشئ قاعدة بيانات Firestore.
- ضع معرّفها في `app/src/main/res/values/firebase_applet_config.xml` (`firestore_database_id`)
  وفي `firebase.json` (حقل `database`). إن لم تسمّها فالقيمة `(default)`.
- انشر القواعد: `firebase login` ثم `firebase deploy --only firestore:rules --project dune-b2643`.
- اختبار القواعد: يعمل تلقائياً في GitHub Actions (`Firestore Rules Tests`) على المحاكي بلا أي أسرار. محلياً: `npm install && npm run test:rules` (يتطلب Java 21).
- القواعد تشترط `email_verified`، لذلك حسابات البريد الجديدة لا تصل إلى Firestore قبل فتح رابط التوثيق.

## 4. Firebase AI Logic و App Check
- Build > AI Logic: فعّل Gemini Developer API وFirebase AI Logic API.
- يستخدم Dune حالياً `gemini-3.5-flash` للمحادثة العامة، و`gemini-3.8-flash` لمسار الردود الصوتية،
  و`gemini-3.5-flash-lite` للمسارات السريعة، و`gemini-3.8-flash-lite-tts` لتحويل النص إلى كلام.
- توليد الصور يتم عبر Dune Image Engine على Cloudflare؛ راجع dune-image-engine/README.md للنشر.
- App Check: سجّل التطبيق بمزوّد Play Integrity (يُستخدم في بناء release فقط، ويعمل مع النسخ المنشورة عبر Google Play).
- بناء debug يستخدم Debug Provider. في نسخة Debug المحدّثة افتح الإعدادات ← «إصلاح اتصال Firebase (Debug)»، انسخ الرمز الظاهر، ثم أضفه من Console > App Check > تطبيق Android > Manage debug tokens. لا تشارك الرمز.

## 5. GitHub Actions (Secrets)
Settings > Secrets and variables > Actions:

| Secret | المحتوى |
|---|---|
| `GOOGLE_SERVICES_JSON` | محتوى الملف كما هو (أو base64) |
| `DEBUG_KEYSTORE_BASE64` | `base64 -w0 debug.keystore` |
| `ADMIN_EMAIL` | بريد المشرف (اختياري) |

`DEBUG_KEYSTORE_BASE64` مهم: بدونه يُولَّد keystore جديد في كل بناء فتتغير بصمة SHA-1 ويفشل تسجيل Google.
لإنشاء keystore ثابت وقراءة بصمته:
```
keytool -genkeypair -keystore debug.keystore -storepass android -alias androiddebugkey \
  -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
keytool -list -v -keystore debug.keystore -alias androiddebugkey -storepass android | grep -E "SHA1|SHA256"
```

## ترحيل المعرّف إلى com.nmakes.Dune (خطوات يدوية)
1. Firebase Console ← Project settings ← Add app ← Android ← الحزمة `com.nmakes.Dune`.
2. Authentication ← Sign-in method ← فعّل Google وEmail/Password.
3. Project settings ← تطبيقك ← Add fingerprint: أضف SHA-1 وSHA-256 لمفتاحي debug وrelease (`./gradlew signingReport` أو ملف signing-fingerprints.yml).
4. نزّل `google-services.json` الجديد وضعه في `app/` (أو في سر CI باسم GOOGLE_SERVICES_JSON).
5. Firestore ← Databases: تأكد أن القاعدة المذكورة في `firebase_applet_config.xml` موجودة في نفس المشروع، وإلا أنشئ قاعدة وحدّث `firestore_database_id` و`firebase.json` و`FIRESTORE_DATABASE_ID` في wrangler.
6. App Check ← Apps ← سجّل التطبيق بمزوّد Play Integrity.
7. تحقق: `python3 scripts/verify-firebase-config.py`.
