package com.ceos24.autedi.global.storage;

import static org.junit.jupiter.api.Assertions.*;

import com.ceos24.autedi.domain.worksheet.entity.FileType;
import com.ceos24.autedi.support.TestWorksheetImages;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** EXIF 방향 태그는 SHORT 외에 BYTE·LONG으로도 기록된다. 삼성 스크린샷은 LONG 타입에 값 0을 쓴다. */
class WorksheetExifOrientationTagTest {
    private final WorksheetImagePreparer preparer = new WorksheetImagePreparer();

    // type, value, 기대 방향
    @ParameterizedTest
    @CsvSource({"3,1,1", "3,6,6", "1,6,6", "4,6,6", "4,8,8", "4,0,1", "3,0,1", "1,0,1"})
    void readsOrientationStoredAsByteShortOrLongAndTreatsZeroAsUpright(int type, int value, int expected)
            throws Exception {
        for (ByteOrder order : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN}) {
            byte[] source = TestWorksheetImages.withOrientationEntry(true, type, value, order);
            PreparedImage result = preparer.prepare(source, FileType.JPG);
            assertEquals(expected, result.orientation());
            // 원본은 2×3. 5~8은 가로·세로가 바뀐다.
            boolean swapped = expected >= 5;
            assertEquals(swapped ? 3 : 2, result.width());
            assertEquals(swapped ? 2 : 3, result.height());
        }
    }

    @ParameterizedTest
    @CsvSource({"2,1", "5,1", "4,9", "3,9", "1,200"})
    void stillRejectsUnsupportedTypesAndOutOfRangeValues(int type, int value) throws Exception {
        byte[] source = TestWorksheetImages.withOrientationEntry(true, type, value, ByteOrder.BIG_ENDIAN);
        assertThrows(IllegalArgumentException.class, () -> preparer.prepare(source, FileType.JPG));
    }

    @Test
    void readsPngEmbeddedOrientationStoredAsLong() throws Exception {
        byte[] source = TestWorksheetImages.withOrientationEntry(false, 4, 6, ByteOrder.BIG_ENDIAN);
        assertEquals(6, preparer.prepare(source, FileType.PNG).orientation());
    }
}
