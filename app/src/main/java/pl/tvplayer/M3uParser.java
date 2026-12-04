package pl.tvplayer;

import java.net.URI;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class M3uParser {
    private static final Pattern ATTRIBUTE = Pattern.compile("([\\w-]+)=\"([^\"]*)\"");
    public static List<Channel> parse(String text, String baseUrl) {
        try { return parse(new StringReader(text), baseUrl); }
        catch (IOException impossible) { throw new java.io.UncheckedIOException(impossible); }
    }
    public static List<Channel> parse(Reader source, String baseUrl) throws IOException {
        BufferedReader reader = source instanceof BufferedReader ? (BufferedReader) source : new BufferedReader(source);
        List<Channel> channels = new ArrayList<>();
        BoundedStringPool metadata=new BoundedStringPool(8192);
        String name = "", group = "Bez kategorii", epg = "", logo = "", xmltv = "", kind="";
        // Parsed once: re-parsing the playlist address for every entry dominated large imports.
        URI base=null; okhttp3.HttpUrl artworkBase=baseUrl==null?null:okhttp3.HttpUrl.parse(baseUrl);
        if(baseUrl!=null) try { base=URI.create(baseUrl); } catch(IllegalArgumentException ignored) {}
        String raw;
        while ((raw = reader.readLine()) != null) {
            String line = raw.replace("\uFEFF", "").trim();
            if (line.startsWith("#EXTM3U")) {
                Matcher header=ATTRIBUTE.matcher(line);
                while(header.find()) if(header.group(1).equalsIgnoreCase("x-tvg-url") || header.group(1).equalsIgnoreCase("url-tvg")) {
                    for(String candidate:header.group(2).trim().split("[,\\s]+")) {
                        try {
                            URI uri=baseUrl==null?URI.create(candidate):URI.create(baseUrl).resolve(candidate);
                            if("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme())) { xmltv="xmltv:"+uri; break; }
                        } catch(IllegalArgumentException ignored) {}
                    }
                }
            } else if (line.startsWith("#EXTINF:")) {
                int comma = -1;
                boolean quoted = false;
                for (int i = 0; i < line.length(); i++) {
                    if (line.charAt(i) == '"') quoted = !quoted;
                    if (line.charAt(i) == ',' && !quoted) { comma = i; break; }
                }
                name = comma >= 0 ? line.substring(comma + 1).trim() : "Kanał";
                group = "Bez kategorii"; epg = ""; logo = ""; kind="";
                Matcher matcher = ATTRIBUTE.matcher(comma >= 0 ? line.substring(0, comma) : line);
                while (matcher.find()) {
                    if (matcher.group(1).equals("group-title")) group = matcher.group(2);
                    if (matcher.group(1).equals("tvg-id")) epg = matcher.group(2);
                    if (matcher.group(1).equals("tvg-logo")) logo = matcher.group(2);
                    if (matcher.group(1).equals("tvg-name") && name.isEmpty()) name = matcher.group(2);
                    if (matcher.group(1).equals("tvg-type") || matcher.group(1).equals("stream-type") || matcher.group(1).equals("type")) {
                        String type=matcher.group(2).toLowerCase(java.util.Locale.ROOT);
                        if(type.equals("movie") || type.equals("vod")) kind="movie";
                        else if(type.equals("episode")) kind="episode";
                        else if(type.equals("live") || type.equals("tv")) kind="tv";
                    }
                }
            } else if (line.startsWith("#EXTGRP:")) {
                group = line.substring(8).trim();
            } else if (!line.isEmpty() && !line.startsWith("#")) {
                try {
                    boolean absolute=line.regionMatches(true,0,"http://",0,7) || line.regionMatches(true,0,"https://",0,8);
                    if(!absolute && baseUrl!=null && base==null) throw new IllegalArgumentException("Nieprawidłowy adres listy.");
                    URI uri = absolute || base == null ? URI.create(line) : base.resolve(line);
                    if ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme())) {
                        channels.add(new Channel(name.isEmpty() ? "Kanał " + (channels.size() + 1) : name,
                                uri.toString(), group.isEmpty() ? "Bez kategorii" : metadata.canonical(group), epg,kind).withLogo(metadata.canonical(artwork(logo,artworkBase))).withGuideSource(xmltv));
                    }
                } catch (IllegalArgumentException ignored) { }
                name = ""; group = "Bez kategorii"; epg = ""; logo = ""; kind="";
            }
        }
        return channels;
    }
    private static String artwork(String value,okhttp3.HttpUrl base) {
        if(value==null || value.trim().isEmpty()) return "";
        okhttp3.HttpUrl absolute=okhttp3.HttpUrl.parse(value.trim());
        if(absolute!=null) return absolute.toString();
        okhttp3.HttpUrl resolved=base==null?null:base.resolve(value.trim());
        return resolved==null?"":resolved.toString();
    }
}
