package com.suebern.kinemote.emote;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EmoteDataTest {

    @Test
    void parsesValidEmotecraftJsonWithBendsAndLoop() {
        String json = """
            {
              "name": "Wave",
              "author": "TestAuthor",
              "description": "Simple wave",
              "emote": {
                "beginTick": 0,
                "endTick": 40,
                "stopTick": 45,
                "isLoop": true,
                "returnTick": 10,
                "degrees": true,
                "moves": [
                  {
                    "tick": 0,
                    "easing": "EASEINOUTSINE",
                    "rightArm": { "pitch": -90.0, "bend": 30.0 }
                  },
                  {
                    "tick": 20,
                    "easing": "LINEAR",
                    "rightArm": { "pitch": -120.0, "bend": 45.0 }
                  }
                ]
              }
            }
            """;

        EmoteData data = EmoteData.read("wave", JsonParser.parseString(json).getAsJsonObject());
        assertEquals("wave", data.id);
        assertEquals("Wave", data.name);
        assertEquals("TestAuthor", data.author);
        assertEquals(0, data.beginTick);
        assertEquals(40, data.endTick);
        assertEquals(45, data.stopTick);
        assertTrue(data.isInfinite);
        assertEquals(10, data.returnToTick);

        EmoteData.Part rightArm = data.part("rightArm");
        assertNotNull(rightArm);
        assertTrue(rightArm.isEnabled());
        assertTrue(rightArm.pitch.enabled);
        assertTrue(rightArm.bend.enabled);
        assertEquals(2, rightArm.pitch.length());
        assertNull(data.part("leftLeg"));
    }

    @Test
    void rejectsJsonMissingEmoteObject() {
        var obj = JsonParser.parseString("{\"name\": \"Invalid\"}").getAsJsonObject();
        assertThrows(JsonParseException.class, () -> EmoteData.read("invalid", obj));
    }

    @Test
    void rejectsNonPositiveEndTick() {
        String json = """
            {
              "emote": {
                "endTick": 0,
                "moves": []
              }
            }
            """;
        var obj = JsonParser.parseString(json).getAsJsonObject();
        assertThrows(JsonParseException.class, () -> EmoteData.read("bad_end", obj));
    }

    @Test
    void rejectsOutOfRangeReturnTickWhenLooped() {
        String json = """
            {
              "emote": {
                "endTick": 20,
                "isLoop": true,
                "returnTick": 25,
                "moves": []
              }
            }
            """;
        var obj = JsonParser.parseString(json).getAsJsonObject();
        assertThrows(JsonParseException.class, () -> EmoteData.read("bad_loop", obj));
    }
}
