package com.github.lunatrius.schematica.station;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrintJobTest {
    /** One block for each tick. */
    private static PrintJob running(final int ticks) {
        final PrintJob job = new PrintJob(UUID.randomUUID(), "x", BlockPos.ZERO, UUID.randomUUID(), "y", true);
        for (int tick = 1; tick <= ticks; tick++) {
            job.cursor++;
            job.mark(tick);
        }
        return job;
    }

    private static CompoundTag afterCrash(final PrintJob job) {
        final CompoundTag tag = job.save(false);
        tag.putUUID("session", UUID.randomUUID());
        return tag;
    }

    @Test
    void goesOnAtTheSamePlaceWhenEverythingWasSavedTogether() {
        for (final CompoundTag tag : new CompoundTag[] { running(20000).save(true), running(20000).save(false) }) {
            final PrintJob job = PrintJob.load(tag);
            assertEquals(20000, job.cursor);
            assertFalse(job.isChecking());
            assertTrue(job.operator);
        }
    }

    @Test
    void looksAgainAtTheLastMinutesAfterACrash() {
        final PrintJob young = PrintJob.load(afterCrash(running(3000)));
        assertEquals(0, young.cursor);
        assertEquals(3000, young.checkUntil);
        final PrintJob old = PrintJob.load(afterCrash(running(20000)));
        assertTrue(old.cursor <= 20000 - 6000 && old.cursor > 20000 - 8000, "goes back to " + old.cursor);
        assertEquals(20000, old.checkUntil);
        assertTrue(old.isChecking());
        // A second crash while checking forgets nothing.
        old.cursor += 100;
        old.mark(1);
        final PrintJob again = PrintJob.load(afterCrash(old));
        assertTrue(again.cursor <= 20000 - 6000);
        assertEquals(20000, again.checkUntil);
    }
}
