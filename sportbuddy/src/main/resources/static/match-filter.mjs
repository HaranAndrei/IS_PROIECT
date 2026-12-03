function distanceInKilometers(from, to) {
    const radians = degrees => degrees * Math.PI / 180;
    const latitudeDelta = radians(to.latitude - from.latitude);
    const longitudeDelta = radians(to.longitude - from.longitude);
    const value = Math.sin(latitudeDelta / 2) ** 2
        + Math.cos(radians(from.latitude)) * Math.cos(radians(to.latitude))
        * Math.sin(longitudeDelta / 2) ** 2;
    return 6371 * 2 * Math.atan2(Math.sqrt(value), Math.sqrt(1 - value));
}

export function filterMatches(matches, {sport = "", level = "", from = "", until = "", maxDistance = null} = {}, origin = null) {
    return matches.filter(match => {
        const sportMatches = !sport || String(match.sport).toLocaleLowerCase("ro-RO") === sport;
        const levelMatches = !level || (match.level ?? "ALL") === level;
        const date = match.startTime.slice(0, 10);
        const dateMatches = (!from || date >= from) && (!until || date <= until);
        let distanceMatches = true;
        if (maxDistance !== null && origin) {
            const latitude = Number(match.fieldLatitude);
            const longitude = Number(match.fieldLongitude);
            distanceMatches = Number.isFinite(latitude) && Number.isFinite(longitude)
                && distanceInKilometers(origin, {latitude, longitude}) <= maxDistance;
        }
        return sportMatches && levelMatches && dateMatches && distanceMatches;
    });
}

export {distanceInKilometers};
