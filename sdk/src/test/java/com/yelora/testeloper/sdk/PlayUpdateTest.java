package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.google.android.play.core.install.model.UpdateAvailability;
import org.junit.Test;

public class PlayUpdateTest {
    private static final long NOW = 5_000_000L;
    private static final long INSTALLED = 30;

    private static PlayUpdate.Info info(final int availability, final int versionCode) {
        return new PlayUpdate.Info() {
            @Override
            public int availability() {
                return availability;
            }

            @Override
            public int versionCode() {
                return versionCode;
            }
        };
    }

    @Test
    public void aNewerBuildIsReportedWithItsVersion() throws Exception {
        PlayUpdate.Answer answer = PlayUpdate.decide(info(UpdateAvailability.UPDATE_AVAILABLE, 31), INSTALLED);
        assertTrue(answer.json().getBoolean("available"));
        assertEquals(31, answer.json().getInt("versionCode"));
    }

    @Test
    public void anUpdateInProgressIsStillAnOffer() {
        PlayUpdate.Answer answer = PlayUpdate.decide(info(UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS, 31), INSTALLED);
        assertTrue(answer.available);
        assertEquals(31, answer.versionCode);
    }

    @Test
    public void theArbitraryVersionWithoutAnUpdateIsNeverRead() throws Exception {
        PlayUpdate.Answer answer = PlayUpdate.decide(new PlayUpdate.Info() {
            @Override
            public int availability() {
                return UpdateAvailability.UPDATE_NOT_AVAILABLE;
            }

            @Override
            public int versionCode() {
                throw new AssertionError("read without an update");
            }
        }, INSTALLED);
        assertNotNull(answer);
        assertFalse(answer.json().getBoolean("available"));
        assertFalse(answer.json().has("versionCode"));

        answer = PlayUpdate.decide(info(UpdateAvailability.UPDATE_NOT_AVAILABLE, 999), INSTALLED);
        assertFalse(answer.available);
        assertFalse(answer.json().has("versionCode"));
    }

    @Test
    public void unknownStaysUnknown() {
        assertNull(PlayUpdate.decide(info(UpdateAvailability.UNKNOWN, 31), INSTALLED));
        assertNull("a value Play may add later", PlayUpdate.decide(info(42, 31), INSTALLED));
    }

    @Test
    public void anythingThrownIsUnknown() {
        assertNull(PlayUpdate.decide(new PlayUpdate.Info() {
            @Override
            public int availability() {
                throw new NoClassDefFoundError("com/google/android/play/core/appupdate/AppUpdateInfo");
            }

            @Override
            public int versionCode() {
                return 31;
            }
        }, INSTALLED));
        assertNull(PlayUpdate.decide(null, INSTALLED));
    }

    @Test
    public void anOfferNotAboveTheInstalledVersionIsUnknown() {
        assertNull(PlayUpdate.decide(info(UpdateAvailability.UPDATE_AVAILABLE, 30), INSTALLED));
        assertNull(PlayUpdate.decide(info(UpdateAvailability.UPDATE_AVAILABLE, 29), INSTALLED));
        assertNull("installed version unreadable", PlayUpdate.decide(info(UpdateAvailability.UPDATE_AVAILABLE, 31), 0));
    }

    @Test
    public void asksAgainOnlyAfterAnHour() {
        PlayUpdate play = new PlayUpdate();
        assertTrue(play.startAsking(NOW));
        assertFalse("still waiting for Play", play.startAsking(NOW + 1));
        play.answered(new PlayUpdate.Answer(false, 0), NOW + 2);
        assertFalse(play.startAsking(NOW + PlayUpdate.ASK_AGAIN_MS - 1));
        assertTrue(play.startAsking(NOW + PlayUpdate.ASK_AGAIN_MS));
    }

    @Test
    public void anAskWithoutAnAnswerDoesNotBlockTheNextOpen() {
        PlayUpdate play = new PlayUpdate();
        assertTrue(play.startAsking(NOW));
        play.answered(null, NOW + 1);
        assertNull(play.pending(NOW + 1));
        assertTrue(play.startAsking(NOW + 2));
    }

    @Test
    public void anUndeliveredAnswerForcesAnUpload() {
        PlayUpdate play = new PlayUpdate();
        assertFalse(PlayUpdate.uploadDue(true, true, play.pending(NOW)));
        PlayUpdate.Answer answer = new PlayUpdate.Answer(true, 31);
        play.answered(answer, NOW);
        assertTrue(PlayUpdate.uploadDue(true, true, play.pending(NOW)));
        assertSame("a failed upload keeps it", answer, play.pending(NOW + 1));
        play.delivered();
        assertFalse(PlayUpdate.uploadDue(true, true, play.pending(NOW + 2)));
        assertTrue("the first upload of a process", PlayUpdate.uploadDue(true, false, null));
        assertTrue("something queued", PlayUpdate.uploadDue(false, true, null));
    }

    @Test
    public void anOldAnswerIsNotSentAsNews() {
        PlayUpdate play = new PlayUpdate();
        play.answered(new PlayUpdate.Answer(true, 31), NOW);
        assertNull(play.pending(NOW + PlayUpdate.ASK_AGAIN_MS));
    }

    @Test
    public void aNewPairingAsksAgain() {
        PlayUpdate play = new PlayUpdate();
        assertTrue(play.startAsking(NOW));
        play.answered(new PlayUpdate.Answer(true, 31), NOW);
        play.reset();
        assertNull(play.pending(NOW));
        assertTrue(play.startAsking(NOW + 1));
    }
}
