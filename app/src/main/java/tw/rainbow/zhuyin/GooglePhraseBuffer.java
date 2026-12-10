package tw.rainbow.zhuyin;

// A Google partial is normally a revised snapshot, not a new utterance.
// Some services reset the snapshot after a pause. Preserve a distinct prior
// phrase in that case, but never append every incremental callback.
final class GooglePhraseBuffer {
    private String prefix="",current="";
    private long lastAt=-1;
    private boolean boundary=false;
    void reset(){prefix="";current="";lastAt=-1;boundary=false;}
    void markBoundary(){boundary=true;}
    String text(){return join(prefix,current);}
    private static String key(String s){
        StringBuilder b=new StringBuilder();
        s.codePoints().filter(Character::isLetterOrDigit)
            .map(Character::toLowerCase).forEach(b::appendCodePoint);
        return b.toString();
    }
    static String join(String a,String b){
        if(a.isEmpty())return b;
        if(b.isEmpty())return a;
        int l=a.codePointBefore(a.length()),r=b.codePointAt(0);
        boolean space=Character.isLetterOrDigit(l)&&Character.isLetterOrDigit(r)
            &&(Character.UnicodeScript.of(l)==Character.UnicodeScript.LATIN||Character.isDigit(l))
            &&(Character.UnicodeScript.of(r)==Character.UnicodeScript.LATIN||Character.isDigit(r));
        return a+(space?" ":"")+b;
    }
    private static boolean related(String a,String b){
        if(a.isEmpty()||b.isEmpty()||a.equals(b)||a.startsWith(b)||b.startsWith(a))return true;
        int n=0;while(n<Math.min(a.length(),b.length())&&a.charAt(n)==b.charAt(n))n++;
        return n>=2&&n*2>=Math.min(a.length(),b.length());
    }
    void accept(String value,long now,boolean finalResult){
        String next=value==null?"":value.trim();
        if(next.isEmpty())return;
        String a=key(current),b=key(next),p=key(prefix);
        // Service may later restore a cumulative snapshot. Do not add its prefix twice.
        if(!p.isEmpty()&&b.startsWith(p)&&b.length()>p.length()&&b.substring(p.length()).startsWith(a)){
            prefix="";current=next;
        }else if(current.isEmpty()||related(a,b)){
            current=next;
        }else if(boundary||(lastAt>=0&&now-lastAt>=650)){
            // Keep the older phrase when the recognizer starts an unrelated snapshot
            // after a pause. A short common suffix/prefix alone is not a boundary.
            prefix=join(prefix,current);current=next;
        }else if(finalResult&&!p.isEmpty()&&b.equals(p)){
            // An unusual stale final containing only a previous checkpoint: retain preview.
        }else{
            current=next;
        }
        lastAt=now;boundary=false;
    }
}
