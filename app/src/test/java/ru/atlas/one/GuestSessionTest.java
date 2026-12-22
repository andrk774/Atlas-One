package ru.atlas.one;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk={26,35})
public class GuestSessionTest {
    @Test public void guestCannotInheritExistingRightsOrResume(){
        CastService.Grant guest=new CastService.Grant("phone",true,true,true);
        assertFalse(guest.sound);
        assertFalse(guest.remote);
        assertFalse(guest.mayReconnect(guest.since+100));
        assertTrue(guest.liveAt(guest.since+599999));
        assertFalse(guest.liveAt(guest.since+600000));
        assertTrue(guest.description().contains("Гость"));
    }
    @Test public void revocationDuringPlaybackEndsEveryChannelAndTicket(){
        CastService.Grant owner=new CastService.Grant("phone",true,true);
        assertTrue(owner.mayReconnect(owner.since+100));
        owner.end();
        assertFalse(owner.liveAt(owner.since+101));
        assertFalse(owner.sound);
        assertFalse(owner.remote);
        assertFalse(owner.mayReconnect(owner.since+101));
    }
}
