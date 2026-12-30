package dev.cleanlauncher.bar;
public class T { static int bad; static void eq(Object a,Object b){ if(!a.equals(b)){bad++;System.out.println("BAD "+a+" != "+b);} }
 static void c(int p){ int[] a=new int[576]; java.util.Arrays.fill(a,p); int t=Logic.tint(a); System.out.printf("%06x -> %s%n",p&0xffffff,t<0?"none":String.format("%06x contrast %.1f",t,1.05/(.05+Logic.lum(t>>16&255,t>>8&255,t&255)))); }
 public static void main(String[] x){
  eq(Logic.apk("releases/sill-1.0.apk"),true); eq(Logic.apk("../x.apk"),false); eq(Logic.apk("https://e.com/x.apk"),false);
  eq(Logic.zip("01234"),true); eq(Logic.zip("1234"),false); eq(Logic.zip("12a45"),false);
  int[] f=new int[64*36]; java.util.Arrays.fill(f,0xff123456); int[] g=Logic.enlarge(f,64,36,192,108); eq(g.length,192*108); eq(g[0],0xff123456); eq(g[192*54+90],0xff123456); eq(g[g.length-1],0xff123456);
  for(int i=0;i<f.length;i++) f[i]=i%64<32?0xff000000:0xffffffff; g=Logic.enlarge(f,64,36,192,108); eq(g[192*50+20],0xff000000); eq(g[192*50+170],0xffffffff);
  eq(Logic.fullSize("https://image.tmdb.org/t/p/w300/a.jpg?v=1"),"https://image.tmdb.org/t/p/original/a.jpg?v=1"); eq(Logic.fullSize("https://x/t/p/w300/a"),"https://x/t/p/w300/a");
  eq(Logic.ended("a","b",5000),true); eq(Logic.ended("a","",5000),true); eq(Logic.ended("a","b",600000),false); eq(Logic.ended("","b",0),false); eq(Logic.ended("a","a",100),false);
  for(int c:new int[]{297,300,289,176}) eq(Logic.spare(c),true); for(int c:new int[]{3,4,19,23,24,25,26,85,164,219,231,223,29,8}) eq(Logic.spare(c),false);
  eq(Logic.skipBy("mix",true),10); eq(Logic.skipBy("mix",false),30); eq(Logic.skipBy("15",true),15); eq(Logic.skipBy("30",true),30); eq(Logic.skipBy("",false),30);
  eq(Logic.skip(5000,-10000,60000),0L); eq(Logic.skip(50000,30000,60000),57000L); eq(Logic.skip(5000,30000,0),35000L);
  // the rows this TV really has
  String[][] tv={{"Recommended for you","HIP-HOP, R&B, THROWBACKS (DRAKE, KENDRICK LAMAR) | PLAYGRND SERIES"},{"Subscriptions","Last Year's Best Games"},{"Subscriptions","Anbernic RG47G1 Review: Yikes All Around"},{"Trending","Clashmas Lights"},{"YouTube Music","Indie music"},{"Free movies from YouTube","Oblivion"}};
  int[] want={0,3,3,2,1,2}; for(int i=0;i<tv.length;i++) eq(Logic.rank(tv[i][0],Logic.mix(tv[i][1],"x")),want[i]); eq(Logic.rank("Recommended for you",false),3); eq(Logic.rank("Paramount+",false),2);
  eq(Logic.rowRank("Recommended"),2); eq(Logic.rowRank("Recommended videos"),2); eq(Logic.rowRank("Music for you"),2); eq(Logic.rowRank("Mixes"),0); eq(Logic.rowRank("Trending"),1); eq(Logic.rowRank(""),1);
  eq(Logic.mix("Mix - Artist","x"),true); eq(Logic.mix("Summer House Mix 2026","x"),true); eq(Logic.mix("DJ Set at the Beach","x"),true); eq(Logic.mix("Anything","https://y/watch?v=1&list=RDabc"),true); eq(Logic.mix("HIP-HOP, R&B, THROWBACKS (BEYONC\u00c9, BUSTA RHYMES, AKON, ...","x"),true); eq(Logic.unfinished(1200000,5163000),true); eq(Logic.unfinished(5000,5163000),false); eq(Logic.unfinished(5150000,5163000),false); eq(Logic.mix("Nobel Minds 2026","x"),false); eq(Logic.mix("How to Mix Concrete","x"),false); eq(Logic.mix("Greatest Debates of 2026 Compilation","x"),false);
  java.util.List<String> row=java.util.Arrays.asList("a","b","c"); eq(Logic.next(row,java.util.Arrays.asList("a")),1); eq(Logic.next(row,java.util.Arrays.asList("b")),0); eq(Logic.next(row,row),-1);
  java.util.List<String> sh=new java.util.ArrayList<String>(); String seq=""+Logic.rotate(row,sh,false)+Logic.rotate(row,sh,false); for(int i=0;i<7;i++) seq+=Logic.rotate(row,sh,true); eq(seq.startsWith("0012"),true); for(int i=1;i<seq.length()-1;i++) if(seq.charAt(i)==seq.charAt(i+1)) eq("repeat in "+seq,""); System.out.println("rotation "+seq);
  java.util.List<String> fresh=java.util.Arrays.asList("x","a","b"); sh.clear(); sh.add("c"); eq(Logic.rotate(fresh,sh,false),0); sh.clear(); sh.add("a"); eq(Logic.rotate(fresh,sh,false),1); eq(Logic.rotate(java.util.Arrays.asList("z"),sh,true),0); eq(Logic.rotate(java.util.Arrays.asList("z"),sh,true),0);
  eq(Logic.bigger("https://i.ytimg.com/vi/abc123/hqdefault.jpg?sqp=x")[0],"https://i.ytimg.com/vi/abc123/maxresdefault.jpg"); eq(Logic.bigger("https://i9.ytimg.com/vi_webp/abc/mqdefault.webp").length,3);
  eq(Logic.bigger("https://m.media-amazon.com/images/S/pv/xyz._UR640,360_SX640_.jpg")[0],"https://m.media-amazon.com/images/S/pv/xyz.jpg"); eq(Logic.bigger("https://thumbnails.cbsig.net/_x/w400/a/b.jpg")[0],"https://thumbnails.cbsig.net/_x/w1920/a/b.jpg"); eq(Logic.bigger("https://e.com/a.jpg").length,1);
  for(int p:new int[]{0xffff0000,0xffffee00,0xff1034c0,0xff20c040,0xff808080,0xff000000,0xffffffff}) c(p);
  System.out.println(bad==0?"logic ok":"FAILED"); } }
