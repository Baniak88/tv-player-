package pl.tvplayer;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class NewestTitlesTest {
    private static Channel film(String name,String group,int id,long added) { return new Channel(name,"http://h/movie/u/p/"+id+".mp4",group,"","movie").withAdded(added); }
    private static List<String> names(NewestTitles.Result result) { List<String> names=new ArrayList<>(); for(Channel channel:result.items()) names.add(channel.name()); return names; }
    @Test public void theProvidersDateDecidesAndAdultTitlesAreLeftOut() {
        NewestTitles newest=new NewestTitles(3); for(int i=1;i<=400;i++) newest.add(film("Film "+i,"Kino",i,i)); newest.add(film("Hot","XXX",999,9999)); newest.add(film("Film 400 4K","Kino",1000,401));
        NewestTitles.Result result=newest.result(); assertTrue(result.dated()); assertEquals(Arrays.asList("Film 400 4K","Film 399","Film 398"),names(result));
    }
    @Test public void polishTitlesComeFirstWhenThereAreEnoughOfThem() {
        NewestTitles newest=new NewestTitles(5); for(int i=1;i<=50;i++) { newest.add(film("EN - Movie "+i,"EN| MOVIES",i,5000+i)); newest.add(film("PL - Film "+i,"PL| FILMY",100+i,i)); }
        assertEquals(Collections.nCopies(5,true),newest.result().items().stream().map(NewestTitles::polish).toList());
    }
    @Test public void aPlaylistWithoutDatesUsesTheHighestNumbers() {
        NewestTitles newest=new NewestTitles(2); for(int i:new int[]{30,95,12,77,41,60,18,22,53,84}) newest.add(film("Film "+i,"Kino",i,0));
        NewestTitles.Result result=newest.result(); assertTrue(result.dated()); assertEquals(Arrays.asList("Film 95","Film 84"),names(result));
        NewestTitles plain=new NewestTitles(2); for(String name:new String[]{"A","B","C"}) plain.add(new Channel(name,"http://h/"+name+".mp4","Kino","","movie")); assertFalse(plain.result().dated()); assertEquals(Arrays.asList("A","B"),names(plain.result()));
    }
    @Test public void countryTagsAreSeparatedFromNames() {
        assertArrayEquals(new String[]{"PL","TVN FHD"},NewestTitles.bare("PL| TVN FHD")); assertArrayEquals(new String[]{"PL","TVN"},NewestTitles.bare("|PL|TVN")); assertArrayEquals(new String[]{"EN","Dune"},NewestTitles.bare("EN - Dune")); assertArrayEquals(new String[]{"","TVP-Info"},NewestTitles.bare("TVP-Info")); assertArrayEquals(new String[]{"","Film"},NewestTitles.bare("Film"));
    }
}
