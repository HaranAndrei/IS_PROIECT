import test from "node:test";
import assert from "node:assert/strict";
import {filterMatches, distanceInKilometers} from "../../main/resources/static/match-filter.mjs";

const matches = [
    {id: 1, sport: "baschet", level: "BEGINNER", startTime: "2026-07-12T10:00:00", fieldLatitude: 46.77, fieldLongitude: 23.59},
    {id: 2, sport: "fotbal", level: "ADVANCED", startTime: "2026-07-13T10:00:00", fieldLatitude: 46.80, fieldLongitude: 23.62},
    {id: 3, sport: "baschet", level: "INTERMEDIATE", startTime: "2026-07-15T10:00:00", fieldLatitude: 46.70, fieldLongitude: 23.50}
];

test("filters matches by sport, level, and inclusive date range", () => {
    const result = filterMatches(matches, {
        sport: "baschet",
        level: "BEGINNER",
        from: "2026-07-12",
        until: "2026-07-12"
    });
    assert.deepEqual(result.map(match => match.id), [1]);
});

test("filters by distance from the chosen location", () => {
    const result = filterMatches(matches, {maxDistance: 3}, {latitude: 46.77, longitude: 23.59});
    assert.deepEqual(result.map(match => match.id), [1]);
});

test("keeps all matches when no distance origin is selected", () => {
    const result = filterMatches(matches, {maxDistance: 3});
    assert.equal(result.length, 3);
});

test("calculates zero distance for identical coordinates", () => {
    assert.equal(distanceInKilometers({latitude: 46.77, longitude: 23.59}, {latitude: 46.77, longitude: 23.59}), 0);
});
