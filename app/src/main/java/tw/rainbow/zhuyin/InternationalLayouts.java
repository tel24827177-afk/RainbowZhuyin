package tw.rainbow.zhuyin;

/** Direct character layouts, not full predictive language engines. */
final class InternationalLayouts {
    static final String[] NAMES={"繁體中文","English","Tiếng Việt","ไทย","日本語","한국어","Indonesia","Melayu","Français","Deutsch","Español","Русский"};
    static final String[] TAGS={"zh-TW","en-US","vi-VN","th-TH","ja-JP","ko-KR","id-ID","ms-MY","fr-FR","de-DE","es-ES","ru-RU"};
    static String[] rows(int lang, boolean shift){
        switch(lang){
            case 3: return shift?new String[]{"๐\"ฎฑธํ๊ณฯญฐ","ฤฆฏโฌ็๋ษศซ","ฉฮฺ์?ฒฬฦ"}:new String[]{"ๆไำพะัีรนยบล","ฟหกดเ้่าสวง","ผปแอิืทมใฝ","ขชจถภคตษ"};
            case 4: return shift?new String[]{"アイウエオカキクケコ","サシスセソタチツテト","ナニヌネノハヒフヘホ","マミムメモヤユヨラリ","ルレロワヲンッャュョ"}:new String[]{"あいうえおかきくけこ","さしすせそたちつてと","なにぬねのはひふへほ","まみむめもやゆよらり","るれろわをんっゃゅょ"};
            case 5: return new String[]{shift?"ㅃㅉㄸㄲㅆㅛㅕㅑㅒㅖ":"ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔ","ㅁㄴㅇㄹㅎㅗㅓㅏㅣ","ㅋㅌㅊㅍㅠㅜㅡ"};
            case 8: return latin(new String[]{"azertyuiop","qsdfghjklm","wxcvbn"},shift);
            case 9: return latin(new String[]{"qwertzuiopü","asdfghjklöä","yxcvbnmß"},shift);
            case 10: return latin(new String[]{"qwertyuiop","asdfghjklñ","zxcvbnm"},shift);
            case 11: return latin(new String[]{"йцукенгшщзхъ","фывапролджэ","ячсмитьбюё"},shift);
            default: return latin(new String[]{"qwertyuiop","asdfghjkl","zxcvbnm"},shift);
        }
    }
    static String[] latin(String[] a,boolean upper){if(upper)for(int i=0;i<a.length;i++)a[i]=a[i].toUpperCase(java.util.Locale.ROOT);return a;}
    static String[] extras(int lang,boolean shift){
        switch(lang){
            case 2:return latin(new String[]{"aàáảãạăằắẳẵặ","âầấẩẫậeèéẻẽẹ","êềếểễệiìíỉĩị","oòóỏõọôồốổỗộ","ơờớởỡợuùúủũụ","ưừứửữựyỳýỷỹỵđ"},shift);
            case 3:return new String[]{"ฃฅฤฦ฿ๆฯ๏","๐๑๒๓๔๕๖๗๘๙","ัิีึืุู็่้๊๋์ํ๎"};
            case 4:return shift?new String[]{"ガギグゲゴザジズゼゾ","ダヂヅデドバビブベボ","パピプペポァィゥェォ","ヴー・ヮ"}:new String[]{"がぎぐげござじずぜぞ","だぢづでどばびぶべぼ","ぱぴぷぺぽぁぃぅぇぉ","ゔー・ゎ"};
            default:return latin(new String[]{"àáâäãåæç","èéêëìíîï","òóôöõœùú","ûüýÿñß¡¿"},shift);
        }
    }
}
