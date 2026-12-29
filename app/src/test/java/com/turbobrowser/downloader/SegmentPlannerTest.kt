package com.turbobrowser.downloader

import com.turbobrowser.downloader.engine.SegmentPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentPlannerTest {

    @Test
    fun `plans exact contiguous segments across 16 connections`() {
        val total = 10_000_003L // non-divisible prime-ish size
        val segments = SegmentPlanner.planInitialSegments(
            downloadId = 1L,
            totalBytes = total,
            supportsRanges = true,
            requestedConnections = 16
        )

        assertEquals(16, segments.size)
        assertEquals(0L, segments.first().startByte)
        assertEquals(total - 1L, segments.last().endByte)

        var expectedStart = 0L
        var sum = 0L
        for (seg in segments) {
            assertEquals("No gap or overlap allowed", expectedStart, seg.startByte)
            assertEquals(seg.startByte, seg.currentByte)
            assertTrue(seg.endByte >= seg.startByte)
            sum += seg.totalBytes
            expectedStart = seg.endByte + 1L
        }
        assertEquals(total, sum)
    }

    @Test
    fun `clamps connections to 32 max`() {
        val total = 64L * 1024L * 1024L
        val segments = SegmentPlanner.planInitialSegments(
            downloadId = 2L,
            totalBytes = total,
            supportsRanges = true,
            requestedConnections = 99
        )
        assertEquals(32, segments.size)
    }

    @Test
    fun `falls back to single segment when server lacks range support`() {
        val segments = SegmentPlanner.planInitialSegments(
            downloadId = 3L,
            totalBytes = 10_000_000L,
            supportsRanges = false,
            requestedConnections = 16
        )
        assertEquals(1, segments.size)
        assertEquals(0L, segments[0].startByte)
        assertEquals(9_999_999L, segments[0].endByte)
    }

    @Test
    fun `falls back to single segment for small files`() {
        val segments = SegmentPlanner.planInitialSegments(
            downloadId = 4L,
            totalBytes = 128L * 1024L,
            supportsRanges = true,
            requestedConnections = 8
        )
        assertEquals(1, segments.size)
    }

    @Test
    fun `computeSplitPoint partitions remaining work with zero overlap`() {
        val start = 1000L
        val end = 1_000_999L
        val split = SegmentPlanner.computeSplitPoint(start, end, minRemainingToSplit = 1024L)
        assertNotNull(split)
        split!!
        assertTrue(split in start until end)
        val leftSize = split - start + 1L
        val rightSize = end - (split + 1L) + 1L
        assertEquals(end - start + 1L, leftSize + rightSize)
    }

    @Test
    fun `computeSplitPoint returns null below threshold`() {
        assertNull(SegmentPlanner.computeSplitPoint(0L, 100L, minRemainingToSplit = 1024L))
    }
}
