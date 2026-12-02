package com.dogus.vacation.apitest.support;

import java.time.DayOfWeek;
import java.time.LocalDate;

import org.opentest4j.TestAbortedException;

/**
 * Tarih aralığı yardımcıları. "Bugün" koşu anında İstanbul saatiyle alınır; sabit tarih yazılmaz.
 *
 * <p>Uygulama kuralları (API_TEST_ANALYSIS.md §6): talep başlangıcı bugünden önce olamaz, başlangıç ve
 * bitiş aynı takvim yılında olmalı, iş günü Pazartesi–Cuma'dır. Bu yıl içinde istenen aralık kalmadıysa
 * senaryo BLOCKED olur (ör. yıl sonuna çok az gün kaldıysa).
 */
public final class Dates {

    private Dates() {
    }

    public static LocalDate today() {
        return LocalDate.now(ApiTestSettings.ZONE);
    }

    public static boolean isWorkingDay(LocalDate date) {
        return date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY;
    }

    /** {@code from} veya sonrasındaki ilk iş günü. */
    public static LocalDate firstWorkingDayFrom(LocalDate from) {
        LocalDate day = from;
        while (!isWorkingDay(day)) {
            day = day.plusDays(1);
        }
        return day;
    }

    /**
     * {@code from} veya sonrasındaki ilk iş gününden başlayan, {@code workingDays} iş günlük aralık.
     *
     * @throws TestAbortedException aralık bu yıl içine sığmıyorsa (senaryo BLOCKED olur)
     */
    public static Range workingDays(LocalDate from, int workingDays) {
        LocalDate start = firstWorkingDayFrom(from);
        LocalDate end = start;
        int counted = 1;
        while (counted < workingDays) {
            end = end.plusDays(1);
            if (isWorkingDay(end)) {
                counted++;
            }
        }
        requireThisYear(start, end, workingDays + " iş günlük aralık");
        return new Range(start, end);
    }

    private static void requireThisYear(LocalDate start, LocalDate end, String what) {
        if (start.getYear() != today().getYear() || end.getYear() != today().getYear()) {
            throw new TestAbortedException(what + " bu takvim yılına sığmıyor (" + start + " – " + end
                    + "); uygulama yılı aşan talebi kabul etmez. Senaryo yeni yılın bakiyeleri açılınca çalıştırılabilir.");
        }
    }

    /**
     * Bir çalışanın sıradaki boş tarihleri. Aynı çalışanı paylaşan senaryolar aralıklarını buradan alır; aralıklar
     * birbirini izler, çakışmaz. Yarından başlar: bugün, başlamış izin gereken senaryoya (CAN-04) bırakılır.
     */
    public static final class Cursor {

        private LocalDate next = today().plusDays(1);

        /** Sıradaki {@code workingDays} iş günlük aralığı ayırır. */
        public synchronized Range take(int workingDays) {
            Range range = workingDays(next, workingDays);
            next = range.end().plusDays(1);
            return range;
        }

        /** Sıradaki aralığı ayırmadan gösterir (talep oluşmaması beklenen denemeler için). */
        public synchronized Range peek(int workingDays) {
            return workingDays(next, workingDays);
        }

        /** Sıradaki Cuma'dan sonraki Salı'ya kadar (3 iş günü) ayırır. */
        public synchronized Range takeFridayToTuesday() {
            LocalDate friday = next;
            while (friday.getDayOfWeek() != DayOfWeek.FRIDAY) {
                friday = friday.plusDays(1);
            }
            Range range = new Range(friday, friday.plusDays(4));
            requireThisYear(range.start(), range.end(), "Cuma–Salı aralığı");
            next = range.end().plusDays(1);
            return range;
        }
    }

    /** @param start başlangıç (dahil)  @param end bitiş (dahil) */
    public record Range(LocalDate start, LocalDate end) {
        @Override
        public String toString() {
            return start + " – " + end;
        }
    }
}
