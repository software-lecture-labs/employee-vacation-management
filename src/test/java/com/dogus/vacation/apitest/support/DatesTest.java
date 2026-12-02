package com.dogus.vacation.apitest.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.opentest4j.TestAbortedException;

/** Tarih yardımcılarının aralık hesabı; ağ ve veritabanı kullanmaz. */
class DatesTest {

    @Test
    void countsOnlyWeekdaysIncludingBothEnds() {
        int year = Dates.today().getYear();
        LocalDate friday = LocalDate.of(year, 1, 1);
        while (friday.getDayOfWeek() != DayOfWeek.FRIDAY) {
            friday = friday.plusDays(1);
        }

        Dates.Range range = Dates.workingDays(friday, 3);

        assertThat(range.start()).isEqualTo(friday);
        assertThat(range.end()).isEqualTo(friday.plusDays(4)); // Cuma, Pazartesi, Salı
    }

    @Test
    void startsOnTheFirstWorkingDayWhenFromIsAWeekend() {
        int year = Dates.today().getYear();
        LocalDate saturday = LocalDate.of(year, 3, 1);
        while (saturday.getDayOfWeek() != DayOfWeek.SATURDAY) {
            saturday = saturday.plusDays(1);
        }

        Dates.Range range = Dates.workingDays(saturday, 1);

        assertThat(range.start()).isEqualTo(saturday.plusDays(2));
        assertThat(range.end()).isEqualTo(range.start());
    }

    @Test
    void aRangeThatDoesNotFitInThisYearBlocksTheScenario() {
        LocalDate lastDay = LocalDate.of(Dates.today().getYear(), 12, 31);

        assertThatThrownBy(() -> Dates.workingDays(lastDay, 5))
                .isInstanceOf(TestAbortedException.class)
                .hasMessageContaining("bu takvim yılına sığmıyor");
    }

    @Test
    void cursorHandsOutConsecutiveRangesStartingTomorrow() {
        // Yılın son günlerinde imleç aralık veremez ve TestAbortedException atar: test atlanmış sayılır.
        Dates.Cursor cursor = new Dates.Cursor();
        LocalDate tomorrow = Dates.today().plusDays(1);

        Dates.Range first = cursor.take(1);
        Dates.Range second = cursor.take(1);

        assertThat(first.start()).isAfterOrEqualTo(tomorrow);
        assertThat(second.start()).isAfter(first.end());
    }
}
