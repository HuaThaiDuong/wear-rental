package com.rentwear.occasion;

public record OccasionDto(Long id, String name, String slug, String description) {

    public static OccasionDto from(Occasion o) {
        return new OccasionDto(o.getId(), o.getName(), o.getSlug(), o.getDescription());
    }
}
