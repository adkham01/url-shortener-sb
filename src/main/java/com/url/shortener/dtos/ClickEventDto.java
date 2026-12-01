package com.url.shortener.dtos;

import java.time.LocalDate;

public record ClickEventDto(LocalDate clickDate, long count) {
}
