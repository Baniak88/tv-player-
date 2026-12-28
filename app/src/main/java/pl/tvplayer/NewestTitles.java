package pl.tvplayer;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Picks the newest films or series while a library is read once, without keeping it in memory. The provider's date decides.
 * Playlists have no dates, but panels number their titles one after another, so there the highest numbers are the newest.
 */
final class NewestTitles {
    record Result(List<Channel> items,boolean dated) {}
    private static final Pattern POLISH=Pattern.compile("(?i)(^|[^a-z])(pl|pol|polska|polski|polskie|polish|lektor|dubbing)([^a-z]|$)"),POLISH_NAME=Pattern.compile("^[\\s|]*PL\\b.*",Pattern.DOTALL),ADULT=Pattern.compile("(?i)xxx|adult|porn|erot|18\\s?\\+|\\+\\s?18"),
        EPISODE=Pattern.compile("(?i)\\bS\\s*\\d{1,3}\\s*[ ._-]*E\\s*\\d{1,4}\\b"),TAG=Pattern.compile("^[\\s|]*([A-Z]{2,3}|4K)\\s*(?:\\|\\s*|[-–:]\\s+)(?=\\S)");
    static boolean adult(Channel channel) { return ADULT.matcher(channel.group()).find() || ADULT.matcher(channel.name()).find(); }
    static boolean polish(Channel channel) { return POLISH.matcher(channel.group()).find() || POLISH_NAME.matcher(channel.name()).matches(); }
    /** "PL - Tytuł" and "EN| Tytuł": the language is a small mark, not a part of the title. Returns {mark, title}. */
    static String[] bare(String name) {
        java.util.regex.Matcher tag=TAG.matcher(name); return tag.find()?new String[]{tag.group(1),name.substring(tag.end())}:new String[]{"",name};
    }
    private static final class Best {
        final int limit; final Map<String,Channel> rows=new HashMap<>(); final Map<String,Long> ranks=new HashMap<>(); long floor=Long.MIN_VALUE;
        Best(int limit) { this.limit=limit; }
        void add(String key,Channel channel,long rank) {
            if(rank<=0 || rank<=floor) return; Long known=ranks.get(key); if(known!=null && known>=rank) return; ranks.put(key,rank); rows.put(key,channel);
            if(ranks.size()>=limit*4) { List<Long> values=new ArrayList<>(ranks.values()); values.sort(Comparator.reverseOrder()); floor=values.get(limit*2-1); ranks.values().removeIf(value -> value<floor); rows.keySet().retainAll(ranks.keySet()); }
        }
        List<Channel> list() { List<String> keys=new ArrayList<>(ranks.keySet()); keys.sort(Comparator.comparingLong((String key) -> ranks.get(key)).reversed().thenComparing(key -> key)); List<Channel> result=new ArrayList<>(); for(String key:keys) { if(result.size()==limit) break; result.add(rows.get(key)); } return result; }
    }
    private final int limit; private final Best dates,polishDates,numbers,polishNumbers; private final Map<String,Channel> first=new LinkedHashMap<>(); private int count,dated,numbered;
    NewestTitles(int limit) { this.limit=limit; dates=new Best(limit); polishDates=new Best(limit); numbers=new Best(limit); polishNumbers=new Best(limit); }
    void add(Channel channel) {
        if(channel.kind().equals("tv") || adult(channel)) return; count++;
        // One card for a film sent in several qualities and one for a series sent as single episodes.
        String title=channel.name(); if(channel.kind().equals("episode")) { java.util.regex.Matcher episode=EPISODE.matcher(title); if(episode.find()) title=title.substring(0,episode.start()); }
        String key=title.replaceAll("(?i)\\b(4k|uhd|fhd|hd)\\b"," ").replaceAll("[\\s|:·_()\\[\\]-]+"," ").trim().toLowerCase(Locale.ROOT); boolean local=polish(channel); long number=number(channel.url());
        if(channel.added()>0) { dated++; dates.add(key,channel,channel.added()); if(local) polishDates.add(key,channel,channel.added()); }
        if(number>0) { numbered++; numbers.add(key,channel,number); if(local) polishNumbers.add(key,channel,number); }
        if(first.size()<limit) first.putIfAbsent(key,channel);
    }
    Result result() {
        if(dated*2>count) { List<Channel> own=polishDates.list(); return new Result(own.size()>=Math.min(10,limit)?own:dates.list(),true); }
        if(count>=10 && numbered>=count*.9) { List<Channel> own=polishNumbers.list(); return new Result(own.size()>=Math.min(10,limit)?own:numbers.list(),true); }
        return new Result(new ArrayList<>(first.values()),false);
    }
    /** ".../movie/user/password/12345.mkv" → 12345. */
    static long number(String url) {
        int end=url.indexOf('?'); if(end<0) end=url.length(); int slash=url.lastIndexOf('/',end-1),dot=url.lastIndexOf('.',end-1); if(dot>slash) end=dot; if(slash<0 || end-slash<2 || end-slash>12 || !url.contains("/movie/") && !url.contains("/series/")) return 0;
        long value=0; for(int i=slash+1;i<end;i++) { char c=url.charAt(i); if(c<'0' || c>'9') return 0; value=value*10+c-'0'; } return value;
    }
}
