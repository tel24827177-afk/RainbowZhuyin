package tw.rainbow.zhuyin;
public final class GooglePhraseBufferTest {
    private static void eq(String expected,String actual){
        if(!expected.equals(actual))throw new AssertionError("expected "+expected+" got "+actual);
    }
    public static void main(String[] args){
        GooglePhraseBuffer b=new GooglePhraseBuffer();
        b.accept("我今天",0,false);b.accept("我今天在公司",100,false);
        b.accept("等一下",1600,false);b.accept("等一下回家",1800,false);
        b.accept("等一下回家",1900,true);
        eq("我今天在公司等一下回家",b.text());
        b.accept("我今天在公司等一下回家",2000,true);
        eq("我今天在公司等一下回家",b.text());
        b.reset();b.accept("你好",0,false);b.accept("你好嗎",120,false);
        eq("你好嗎",b.text());
        b.reset();b.accept("今天去公司",0,false);b.markBoundary();
        b.accept("明天放假",200,true);eq("今天去公司明天放假",b.text());
        b.reset();b.accept("hello world",0,false);b.accept("see you",1500,true);
        eq("hello world see you",b.text());
        b.reset();b.accept("我去公司",0,false);b.accept("我到公司",100,true);
        eq("我到公司",b.text());
        b.reset();eq("",b.text());
        System.out.println("GooglePhraseBuffer tests passed");
    }
}
