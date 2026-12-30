# دليل النشر

## مفتاح الرفع (مرة واحدة، واحتفظ بنسخة منه ومن كلمة السر)
    keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
    base64 -w0 upload.jks > upload.b64
أسرار GitHub (Settings > Secrets and variables > Actions):
KEYSTORE_BASE64 (محتوى upload.b64) و KEYSTORE_PASSWORD و KEY_ALIAS (upload) و KEY_PASSWORD.
لا ترفع upload.jks إلى المستودع. ثم: Actions > Build release AAB > Run workflow.

## قبل الرفع
- البريد مضاف في LegalNotice.kt و privacy-policy.html.
- انشر privacy-policy.html على رابط عام (GitHub Pages مثلاً).
- زد versionCode مع كل رفع.

## Play Console
- Data safety: لا جمع ولا مشاركة للبيانات.
- Government apps: التطبيق غير حكومي.
- Ads: لا. ثم أكمل تصنيف المحتوى والجمهور المستهدف (18+ مناسب).
- صور المتجر: أيقونة 512x512، وصورة 1024x500، ولقطتا شاشة على الأقل.

## وصف المتجر (مقترح)
اختبر فهمك للقوانين المغربية بأسئلة اختيار من متعدد، مع وضعي التدريب والامتحان، دون إنترنت.
تنبيه: تطبيق تعليمي مستقل لا يمثل أي جهة حكومية. مصادر النصوص: https://www.sgg.gov.ma و https://adala.justice.gov.ma
