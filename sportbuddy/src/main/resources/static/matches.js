import {goToLogin, request, sessionKey} from "./session.js";
import {filterMatches} from "./match-filter.mjs";

const message = document.querySelector("#matches-message");
const status = document.querySelector("#matches-status");
const retry = document.querySelector("#retry-matches");
const list = document.querySelector("#match-list");
const template = document.querySelector("#match-template");
const matchFormSection = document.querySelector(".match-create-section");
const feedHeading = document.querySelector("#matches-feed-heading");
const matchCategories = document.querySelector("#my-match-categories");
const matchForm = document.querySelector("#match-form");
const formFields = document.querySelector("#match-form-fields");
const formHeading = document.querySelector("#create-match-heading");
const sportSelect = document.querySelector("#match-sport");
const fieldOptions = document.querySelector("#match-field-options");
const fieldHelp = document.querySelector("#field-help");
const dateInput = document.querySelector("#match-date");
const durationSelect = document.querySelector("#match-duration");
const maxPlayersInput = document.querySelector("#match-max-players");
const slotOptions = document.querySelector("#match-slot-options");
const slotHelp = document.querySelector("#slot-help");
const cancelEdit = document.querySelector("#cancel-match-edit");
const createButton = document.querySelector("#create-match");
const createStatus = document.querySelector("#create-status");
const actionStatus = document.querySelector("#match-action-status");
const deleteDialog = document.querySelector("#match-delete-dialog");
const deleteForm = document.querySelector("#delete-match-form");
const deleteStatus = document.querySelector("#delete-match-status");
const cancelDelete = document.querySelector("#cancel-match-delete");
const confirmDelete = document.querySelector("#confirm-match-delete");
const startedDeleteNotice = "Meciul a început și nu mai poate fi șters.";
const filterSport = document.querySelector("#filter-sport");
const filterLevel = document.querySelector("#filter-level");
const filterDateFrom = document.querySelector("#filter-date-from");
const filterDateTo = document.querySelector("#filter-date-to");
const filterDistance = document.querySelector("#filter-distance");
const filterStatus = document.querySelector("#filter-status");
const useLocationButton = document.querySelector("#use-location");
const clearFiltersButton = document.querySelector("#clear-filters");
const chatDialog = document.querySelector("#chat-dialog");
const chatForm = document.querySelector("#chat-form");
const chatMessages = document.querySelector("#chat-messages");
const chatStatus = document.querySelector("#chat-status");
const chatInput = document.querySelector("#chat-content");
const reviewDialog = document.querySelector("#review-dialog");
const reviewForm = document.querySelector("#review-form");
const revieweeSelect = document.querySelector("#review-reviewee");
const reviewStatus = document.querySelector("#review-status");
const reviewHistoryDialog = document.querySelector("#review-history-dialog");
const reviewHistoryList = document.querySelector("#review-history-list");
const reviewHistoryStatus = document.querySelector("#review-history-status");
const dateTime = new Intl.DateTimeFormat("ro-RO", {
    dateStyle: "long", timeStyle: "short", timeZone: "UTC"
});
const time = new Intl.DateTimeFormat("ro-RO", {timeStyle: "short", timeZone: "UTC"});
const bookingDate = new Intl.DateTimeFormat("sv-SE", {dateStyle: "short", timeZone: "Europe/Bucharest"});
const bookingDateTime = new Intl.DateTimeFormat("sv-SE", {
    dateStyle: "short", timeStyle: "medium", timeZone: "Europe/Bucharest"
});
const view = new URLSearchParams(location.search).get("view");
const browseAvailable = view === "available";
const browseMine = view === "mine";

let currentUser;
let sportsFields = [];
let fieldsLoaded = false;
let fieldsLoadFailed = false;
let matchesById = new Map();
let editingMatch = null;
let deletingMatchId = null;
let activeSlotRequest = 0;
let canKeepSavedTime = false;
let allMatches = [];
let myMatches = null;
let selectedCategory = "upcoming";
let participantsByMatch = new Map();
let userCoordinates = null;
let filterNotice = "";
let activeChatMatchId = null;
let chatPollingTimer = null;
let activeReviewMatchId = null;
const chatTime = new Intl.DateTimeFormat("ro-RO", {
    dateStyle: "short", timeStyle: "short", timeZone: "UTC"
});

const levelNames = {
    ALL: "Orice nivel",
    BEGINNER: "Începător",
    INTERMEDIATE: "Intermediar",
    ADVANCED: "Avansat"
};

const categoryDetails = {
    upcoming: {title: "Înscrieri viitoare", empty: "Nu ești înscris la niciun meci viitor."},
    organized: {title: "Meciuri organizate de mine", empty: "Nu ai organizat încă niciun meci."},
    history: {title: "Istoricul participărilor", empty: "Încă nu ai meciuri încheiate în istoric."}
};

function bookingNow() {
    return bookingDateTime.format(new Date()).replace(" ", "T");
}

function hideStartedMatchDeleteActions() {
    const buttons = list.querySelectorAll(".match-delete:not([hidden])");
    if (buttons.length === 0 && !deleteDialog.open) return;

    const now = bookingNow();
    for (const button of buttons) {
        const matchId = button.closest(".match-card").dataset.matchId;
        if (matchesById.get(matchId).startTime <= now) button.hidden = true;
    }
    if (deleteDialog.open && matchesById.get(deletingMatchId)?.startTime <= now) {
        confirmDelete.hidden = true;
        deleteStatus.textContent = startedDeleteNotice;
    }
}

function showRequestError(target, error, fallback, conflict) {
    if (error.status === 401) {
        goToLogin(true);
        return;
    }

    if (error.status === 409 && conflict) {
        target.textContent = conflict;
    } else if (error.status === 400) {
        target.textContent = "Verifică datele introduse și încearcă din nou.";
    } else {
        target.textContent = fallback;
    }
}

function updateSaveButton() {
    createButton.disabled = !canKeepSavedTime && !slotOptions.querySelector("input:checked");
}

function renderFilterSports(matches) {
    const selected = filterSport.value;
    const sports = new Map(matches
        .map(match => [String(match.sport).toLocaleLowerCase("ro-RO"), match.sport])
        .sort((left, right) => left[1].localeCompare(right[1], "ro")));
    if (selected && !sports.has(selected)) sports.set(selected, selected);
    filterSport.replaceChildren(new Option("Toate sporturile", ""));
    for (const [value, label] of sports) filterSport.add(new Option(label, value));
    filterSport.value = selected;
}

function applyMatchFilters() {
    const from = filterDateFrom.value;
    const until = filterDateTo.value;
    const maxDistance = filterDistance.value === "" ? null : Number(filterDistance.value);
    if (from && until && from > until) {
        filterStatus.textContent = "Data de început trebuie să fie înaintea datei de sfârșit.";
        renderMatches([], participantsByMatch);
        list.hidden = true;
        status.textContent = "Corectează intervalul de date din filtre.";
        message.hidden = false;
        retry.hidden = true;
        return;
    }
    if (maxDistance !== null && !filterDistance.validity.valid) {
        filterStatus.textContent = "Distanța trebuie să fie între 1 și 100 km.";
        return;
    }

    const filtered = filterMatches(allMatches, {
        sport: filterSport.value,
        level: filterLevel.value,
        from,
        until,
        maxDistance: userCoordinates ? maxDistance : null
    }, userCoordinates);

    renderMatches(filtered, participantsByMatch);
    list.hidden = filtered.length === 0;
    message.hidden = filtered.length > 0;
    retry.hidden = allMatches.length > 0;
    if (filtered.length === 0) {
        status.textContent = allMatches.length === 0
            ? (browseAvailable ? "Nu sunt meciuri cu înscrieri deschise momentan." : "Nu sunt meciuri momentan.")
            : "Niciun meci nu corespunde filtrelor alese.";
        filterStatus.textContent = filterNotice;
    } else {
        status.textContent = "";
        filterStatus.textContent = filterNotice;
    }
}

function useCurrentLocation() {
    if (!navigator.geolocation) {
        filterNotice = "Browserul nu oferă acces la locație. Filtrul de distanță nu este disponibil.";
        applyMatchFilters();
        return;
    }
    useLocationButton.disabled = true;
    filterNotice = "Se obține poziția…";
    filterStatus.textContent = filterNotice;
    navigator.geolocation.getCurrentPosition(position => {
        userCoordinates = {
            latitude: position.coords.latitude,
            longitude: position.coords.longitude
        };
        filterDistance.disabled = false;
        if (!filterDistance.value) filterDistance.value = "10";
        filterNotice = "Poziția ta este folosită pentru filtrarea după distanță.";
        useLocationButton.disabled = false;
        applyMatchFilters();
    }, () => {
        filterNotice = "Nu am putut obține poziția. Verifică permisiunea de localizare și încearcă din nou.";
        useLocationButton.disabled = false;
        applyMatchFilters();
    }, {enableHighAccuracy: false, maximumAge: 300000, timeout: 10000});
}

function normalizedFieldName(name) {
    return name.normalize("NFD").replace(/\p{M}+/gu, "").trim().replace(/\s+/g, " ").toLocaleLowerCase("ro-RO");
}

function updateFieldOptions({name = "", id = null} = {}) {
    const selectedSport = sportSelect.value.toLocaleLowerCase("ro-RO");
    const matchingFields = sportsFields.filter(field =>
        String(field.sport).toLocaleLowerCase("ro-RO") === selectedSport
    ).sort((left, right) => left.name.localeCompare(right.name, "ro"));
    const normalizedName = normalizedFieldName(name);
    const preferredField = matchingFields.find(field =>
        id === null ? normalizedFieldName(field.name) === normalizedName : field.id === id
    );
    const choices = matchingFields.map(field => {
        const label = document.createElement("label");
        label.className = "field-option";
        const radio = document.createElement("input");
        radio.type = "radio";
        radio.name = "field";
        radio.value = String(field.id);
        radio.required = true;
        radio.checked = field === preferredField;

        const text = document.createElement("span");
        const name = document.createElement("strong");
        const address = document.createElement("span");
        name.textContent = field.name;
        address.textContent = field.address;
        text.append(name, address);
        label.append(radio, text);
        return label;
    });
    fieldOptions.replaceChildren(...choices);
    if (fieldsLoadFailed) {
        fieldHelp.textContent = "Nu am putut încărca terenurile. Reîncarcă pagina și încearcă din nou.";
    } else if (!selectedSport) {
        fieldHelp.textContent = "Alege sportul ca să vezi terenurile.";
    } else if (matchingFields.length === 0) {
        fieldHelp.textContent = "Nu există terenuri înregistrate pentru acest sport.";
    } else {
        fieldHelp.textContent = "";
    }
}

function savedStart(fieldId, date, duration) {
    if (editingMatch && Number(fieldId) === editingMatch.fieldId
            && date === editingMatch.startTime.slice(0, 10) && Number(duration) === editingMatch.durationHours) {
        return editingMatch.startTime;
    }
    return null;
}

async function loadSlots() {
    const requestId = ++activeSlotRequest;
    const fieldId = fieldOptions.querySelector("input:checked")?.value;
    const date = dateInput.value;
    const durationHours = durationSelect.value;
    const currentTime = slotOptions.querySelector("input:checked")?.value;
    const savedTime = savedStart(fieldId, date, durationHours)?.slice(11, 16);
    slotOptions.replaceChildren();
    canKeepSavedTime = false;
    updateSaveButton();
    if (!fieldId || !date || !dateInput.validity.valid) {
        slotHelp.textContent = "Alege terenul și data pentru a vedea orele libere.";
        return;
    }

    slotHelp.textContent = "Se încarcă orele libere…";
    const params = new URLSearchParams({fieldId, date, durationHours});
    if (editingMatch) params.set("matchId", editingMatch.id);

    try {
        const token = sessionStorage.getItem(sessionKey);
        const slots = await request("/api/matches/available-slots?" + params, {token});
        if (requestId !== activeSlotRequest) return;
        const hours = slots.map(slot => slot.slice(0, 5));
        canKeepSavedTime = Boolean(savedTime);
        const showSavedTime = savedTime && !hours.includes(savedTime);
        const selectedTime = hours.includes(currentTime) ? currentTime : savedTime;

        for (const hour of hours) {
            const label = document.createElement("label");
            label.className = "slot-option";
            const radio = document.createElement("input");
            radio.name = "hour";
            radio.type = "radio";
            radio.value = hour;
            radio.required = !canKeepSavedTime;
            radio.checked = hour === selectedTime;
            label.append(radio, hour);
            slotOptions.append(label);
        }
        slotHelp.textContent = showSavedTime
            ? `Ora salvată (${savedTime}) se păstrează dacă lași necompletată ora de începere.`
            : hours.length === 0 ? "Nu sunt ore libere în programul terenului pentru data și durata alese." : "";
        updateSaveButton();
    } catch (error) {
        if (requestId !== activeSlotRequest) return;
        showRequestError(slotHelp, error, "Nu am putut încărca orele. Schimbă data sau durata și încearcă din nou.");
    }
}

function renderSports(selectedSport = "", preferredField) {
    const knownSports = new Map([
        ["baschet", "Baschet"],
        ["fotbal", "Fotbal"],
        ["tenis", "Tenis"]
    ]);
    for (const field of sportsFields) {
        if (field.sport && !knownSports.has(String(field.sport).toLocaleLowerCase("ro-RO"))) {
            knownSports.set(String(field.sport).toLocaleLowerCase("ro-RO"), field.sport);
        }
    }

    sportSelect.replaceChildren(new Option("Alege sportul", ""));
    for (const [value, label] of knownSports) {
        sportSelect.add(new Option(label, value));
    }
    sportSelect.value = knownSports.has(selectedSport) ? selectedSport : "";
    updateFieldOptions(preferredField);
    loadSlots();
}

async function loadSportsFields(token) {
    if (fieldsLoaded) return;

    try {
        const fields = await request("/api/fields", {token});
        if (!Array.isArray(fields)) throw new Error("Lista terenurilor este invalidă");
        sportsFields = fields;
        fieldsLoadFailed = false;
        const selection = new URLSearchParams(location.search);
        renderSports(selection.get("sport") ?? "", {name: selection.get("court") ?? ""});
        fieldsLoaded = true;
    } catch {
        fieldsLoadFailed = true;
        renderSports();
    }
}

function renderMatches(matches, participantsByMatch) {
    matchesById = new Map(allMatches.map(match => [String(match.id), match]));
    const cards = document.createDocumentFragment();
    const now = bookingNow();
    const localNow = new Date(now + "Z").getTime();
    for (const match of matches) {
        const card = template.content.cloneNode(true);
        const item = card.querySelector(".match-card");
        const participants = participantsByMatch.get(String(match.id));
        const attendeeList = card.querySelector(".participant-list");
        const joinButton = card.querySelector(".match-join");
        const leaveButton = card.querySelector(".match-leave");
        const fullMessage = card.querySelector(".match-full");
        const upcoming = match.startTime > now;
        const matchEnd = new Date(match.startTime + "Z").getTime() + match.durationHours * 3600000;
        const finished = matchEnd <= localNow;
        const isOrganizer = String(match.organizerId) === String(currentUser.id);
        const isParticipant = Array.isArray(participants) && participants.some(participant =>
            String(participant.user?.id) === String(currentUser.id)
        );

        item.dataset.matchId = match.id;
        card.querySelector(".match-sport").textContent = match.sport;
        card.querySelector(".match-field").textContent = match.fieldName;
        card.querySelector(".match-level").textContent = levelNames[match.level ?? "ALL"] ?? "Orice nivel";

        // The API sends a wall-clock time without a time zone.
        const start = card.querySelector(".match-start");
        const clockTime = new Date(match.startTime + "Z");
        start.dateTime = match.startTime;
        start.textContent = Number.isNaN(clockTime.getTime())
            ? match.startTime.replace("T", " ")
            : dateTime.format(clockTime);
        if (!Number.isNaN(clockTime.getTime())) {
            const endTime = new Date(clockTime.getTime() + match.durationHours * 3600000);
            card.querySelector(".match-end").textContent = " – " + time.format(endTime);
        }

        card.querySelector(".match-spots").textContent = match.availableSpots;
        card.querySelector(".match-capacity").textContent = "din " + match.maxPlayers;
        card.querySelector(".match-availability").dataset.full = String(match.availableSpots === 0);
        card.querySelector(".participant-count").textContent = "(" + (participants?.length ?? "?") + ")";

        if (Array.isArray(participants) && participants.length > 0) {
            for (const participant of participants) {
                const entry = document.createElement("li");
                const user = participant.user;
                const name = document.createElement("span");
                name.textContent = user?.name || user?.email || "Jucător";
                entry.append(name);
                if (user?.ratingCount > 0) {
                    const rating = document.createElement("span");
                    rating.className = "participant-rating";
                    rating.textContent = `★ ${Number(user.rating).toFixed(1)} (${user.ratingCount})`;
                    entry.append(rating);
                }
                if (user?.id) {
                    const historyButton = document.createElement("button");
                    historyButton.type = "button";
                    historyButton.dataset.action = "review-history";
                    historyButton.dataset.userId = user.id;
                    historyButton.dataset.userName = user.name || "Jucător";
                    historyButton.textContent = "Recenzii";
                    entry.append(historyButton);
                }
                attendeeList.append(entry);
            }
        } else {
            const empty = document.createElement("li");
            empty.className = "participant-empty";
            empty.textContent = Array.isArray(participants)
                ? "Niciun participant înscris încă."
                : "Lista participanților nu este disponibilă momentan.";
            attendeeList.append(empty);
        }

        joinButton.hidden = !upcoming || isParticipant || match.availableSpots === 0;
        leaveButton.hidden = !isParticipant;
        fullMessage.hidden = !upcoming || isParticipant || match.availableSpots !== 0;
        card.querySelector(".match-edit").hidden = browseAvailable || !isOrganizer;
        card.querySelector(".match-delete").hidden = browseAvailable || !isOrganizer || !upcoming;
        card.querySelector(".match-chat").hidden = !isParticipant;
        card.querySelector(".match-review").hidden = !finished || !isParticipant
            || !Array.isArray(participants) || participants.length < 2;
        cards.append(card);
    }
    list.replaceChildren(cards);
}

function renderMyMatches() {
    const category = categoryDetails[selectedCategory];
    feedHeading.textContent = category.title;
    for (const button of matchCategories.querySelectorAll("button")) {
        button.setAttribute("aria-pressed", String(button.dataset.category === selectedCategory));
    }
    if (!myMatches) return;

    const matches = myMatches[selectedCategory];
    renderMatches(matches, participantsByMatch);
    list.hidden = matches.length === 0;
    message.hidden = matches.length > 0;
    status.textContent = matches.length === 0 ? category.empty : "";
    retry.hidden = true;
}

async function loadMatches() {
    const token = sessionStorage.getItem(sessionKey);
    if (!token) {
        goToLogin();
        return;
    }

    message.hidden = false;
    status.textContent = "Se încarcă meciurile…";
    retry.hidden = true;
    let profileLoaded = false;
    try {
        currentUser = await request("/api/me", {token});
        profileLoaded = true;
        document.querySelector("#account-name").textContent = currentUser.name;
        document.querySelector("#account-email").textContent = currentUser.email;
        document.querySelector("#account-rating").textContent = currentUser.ratingCount > 0
            ? `★ ${Number(currentUser.rating).toFixed(1)} (${currentUser.ratingCount} evaluări)`
            : "Fără evaluări încă";
        document.querySelector("#signed-in-details").hidden = false;

        const feedPath = browseMine ? "/api/matches/mine" : browseAvailable ? "/api/matches/available" : "/api/matches/overview";
        const [feed] = await Promise.all([
            request(feedPath, {token}),
            browseAvailable ? null : loadSportsFields(token)
        ]);
        const matches = browseMine
            ? [...new Map(Object.values(feed).flat().map(match => [match.id, match])).values()]
            : feed;

        const participantEntries = await Promise.all(matches.map(async match => {
            try {
                const participants = await request(`/api/matches/${match.id}/participants`, {token});
                return [String(match.id), participants];
            } catch {
                return [String(match.id), null];
            }
        }));
        allMatches = matches;
        participantsByMatch = new Map(participantEntries);
        if (browseMine) {
            myMatches = feed;
            renderMyMatches();
        } else {
            renderFilterSports(matches);
            applyMatchFilters();
        }
    } catch (error) {
        if (error.status === 401 || (!profileLoaded && error.status === 404)) {
            goToLogin(true);
        } else {
            status.textContent = "Nu am putut încărca meciurile.";
            retry.hidden = false;
        }
    }
}

function resetMatchForm() {
    editingMatch = null;
    if (browseMine) matchFormSection.hidden = true;
    matchForm.reset();
    dateInput.min = bookingDate.format(new Date());
    maxPlayersInput.min = "2";
    formHeading.textContent = "Creează un meci";
    createButton.textContent = "Creează meciul";
    cancelEdit.hidden = true;
    updateFieldOptions();
    loadSlots();
}

function editMatch(match) {
    editingMatch = match;
    matchFormSection.hidden = false;
    formHeading.textContent = "Modifică meciul";
    createButton.textContent = "Salvează modificările";
    cancelEdit.hidden = false;
    createStatus.textContent = "";
    dateInput.value = match.startTime.slice(0, 10);
    const today = bookingDate.format(new Date());
    dateInput.min = dateInput.value < today ? dateInput.value : today;
    durationSelect.value = String(match.durationHours);
    document.querySelector("#match-level").value = match.level ?? "ALL";
    maxPlayersInput.min = String(Math.min(2, match.maxPlayers));
    maxPlayersInput.value = match.maxPlayers;
    slotOptions.replaceChildren();
    renderSports(match.sport.toLocaleLowerCase("ro-RO"), {id: match.fieldId});
    formHeading.focus();
}

matchForm.addEventListener("submit", async event => {
    event.preventDefault();
    createStatus.textContent = "";
    if (formFields.disabled || !matchForm.reportValidity()) return;
    const formData = new FormData(matchForm);
    if (!formData.get("field") || (!formData.get("hour") && !canKeepSavedTime)) {
        createStatus.textContent = "Alege terenul și un interval disponibil.";
        return;
    }

    const token = sessionStorage.getItem(sessionKey);
    if (!token) {
        goToLogin();
        return;
    }

    const fieldId = Number(formData.get("field"));
    const date = formData.get("date");
    const durationHours = Number(formData.get("durationHours"));
    const hour = formData.get("hour");
    const saved = savedStart(fieldId, date, durationHours);
    const match = editingMatch;
    const body = {
        sport: formData.get("sport"),
        level: formData.get("level"),
        startTime: saved && (!hour || saved.slice(11, 16) === hour) ? saved : `${date}T${hour}:00`,
        maxPlayers: Number(formData.get("maxPlayers")),
        durationHours
    };

    formFields.disabled = true;
    try {
        await request(match ? `/api/matches/${match.id}` : "/api/matches", {
            method: match ? "PUT" : "POST",
            token,
            body: match ? {...body, fieldId, playersNeeded: match.playersNeeded} : {...body, field: {id: fieldId}}
        });
        resetMatchForm();
        const saveStatus = browseMine ? actionStatus : createStatus;
        saveStatus.textContent = match ? "Modificările au fost salvate." : "Meciul a fost creat. Ești deja înscris.";
        await loadMatches();
    } catch (error) {
        showRequestError(createStatus, error, "Nu am putut salva meciul. Încearcă din nou.",
            match ? "Meciul a început, intervalul a fost ocupat sau capacitatea e sub numărul de înscriși."
                : "Intervalul a fost ocupat între timp. Alege altă oră.");
        if (error.status === 409) await loadSlots();
    } finally {
        formFields.disabled = false;
    }
});

async function openMatchChat(matchId) {
    const match = matchesById.get(String(matchId));
    if (!match) return;
    activeChatMatchId = String(matchId);
    document.querySelector("#chat-match-name").textContent = `${match.sport} · ${match.fieldName}`;
    chatMessages.replaceChildren();
    chatStatus.textContent = "Se încarcă mesajele…";
    chatDialog.showModal();
    await loadChatMessages();
    if (chatPollingTimer) clearInterval(chatPollingTimer);
    chatPollingTimer = setInterval(loadChatMessages, 10000);
    chatInput.focus();
}

let chatLoading = false;
async function loadChatMessages() {
    const matchId = activeChatMatchId;
    const token = sessionStorage.getItem(sessionKey);
    if (!matchId || !token || !chatDialog.open || chatLoading) return;
    chatLoading = true;
    const wasNearBottom = chatMessages.scrollHeight - chatMessages.scrollTop - chatMessages.clientHeight < 60;
    try {
        const messages = await request(`/api/matches/${matchId}/messages`, {token});
        if (!chatDialog.open || activeChatMatchId !== matchId) return;
        const fragment = document.createDocumentFragment();
        for (const message of messages) {
            const item = document.createElement("li");
            item.className = "chat-message";
            item.dataset.own = String(String(message.senderId) === String(currentUser.id));
            const sender = document.createElement("strong");
            sender.textContent = message.senderName;
            const sentAt = document.createElement("time");
            sentAt.dateTime = message.sentAt;
            const timestamp = new Date(message.sentAt + "Z");
            sentAt.textContent = Number.isNaN(timestamp.getTime()) ? "" : chatTime.format(timestamp);
            const content = document.createElement("p");
            content.textContent = message.content;
            item.append(sender, sentAt, content);
            fragment.append(item);
        }
        chatMessages.replaceChildren(fragment);
        chatStatus.textContent = messages.length === 0 ? "Nu au fost trimise mesaje încă." : "";
        if (wasNearBottom) chatMessages.scrollTop = chatMessages.scrollHeight;
    } catch (error) {
        showRequestError(chatStatus, error, "Nu am putut încărca mesajele chatului.");
    } finally {
        chatLoading = false;
    }
}

async function openReviewForm(matchId) {
    const participants = participantsByMatch.get(String(matchId));
    if (!Array.isArray(participants)) return;
    activeReviewMatchId = String(matchId);
    reviewForm.reset();
    revieweeSelect.replaceChildren(new Option("Se încarcă participanții…", ""));
    reviewStatus.textContent = "Se verifică evaluările existente…";
    document.querySelector("#submit-review").disabled = true;
    reviewDialog.showModal();

    const token = sessionStorage.getItem(sessionKey);
    try {
        const existing = await request(`/api/matches/${matchId}/reviews`, {token});
        const alreadyReviewed = new Set(existing
            .filter(review => String(review.reviewerId) === String(currentUser.id))
            .map(review => String(review.revieweeId)));
        const eligible = participants.filter(participant =>
            String(participant.user?.id) !== String(currentUser.id)
            && !alreadyReviewed.has(String(participant.user?.id))
        );
        revieweeSelect.replaceChildren();
        for (const participant of eligible) {
            revieweeSelect.add(new Option(
                participant.user?.name || "Jucător",
                String(participant.user?.id)
            ));
        }
        if (eligible.length === 0) {
            revieweeSelect.add(new Option("Nu mai există participanți de evaluat", ""));
            reviewStatus.textContent = "Ai evaluat deja toți ceilalți participanți la acest meci.";
        } else {
            reviewStatus.textContent = "Poți trimite o singură evaluare pentru fiecare participant.";
            document.querySelector("#submit-review").disabled = false;
        }
    } catch (error) {
        revieweeSelect.replaceChildren(new Option("Participanții nu sunt disponibili", ""));
        showRequestError(reviewStatus, error, "Nu am putut verifica evaluările existente.");
    }
}

async function openReviewHistory(userId, userName) {
    document.querySelector("#review-history-name").textContent = userName;
    reviewHistoryList.replaceChildren();
    reviewHistoryStatus.textContent = "Se încarcă recenziile…";
    reviewHistoryDialog.showModal();
    const token = sessionStorage.getItem(sessionKey);
    try {
        const reviews = await request(`/api/users/${userId}/reviews`, {token});
        if (reviews.length === 0) {
            reviewHistoryStatus.textContent = "Acest utilizator nu are recenzii încă.";
            return;
        }
        reviewHistoryStatus.textContent = "";
        for (const review of reviews) {
            const item = document.createElement("li");
            const heading = document.createElement("strong");
            heading.textContent = `${review.rating}/5 · ${review.sport} · de la ${review.reviewerName}`;
            const date = document.createElement("time");
            date.dateTime = review.createdAt;
            const timestamp = new Date(review.createdAt + "Z");
            date.textContent = Number.isNaN(timestamp.getTime()) ? "" : dateTime.format(timestamp);
            item.append(heading, date);
            if (review.comment) {
                const comment = document.createElement("p");
                comment.textContent = review.comment;
                item.append(comment);
            }
            reviewHistoryList.append(item);
        }
    } catch (error) {
        showRequestError(reviewHistoryStatus, error, "Nu am putut încărca istoricul recenziilor.");
    }
}

chatForm.addEventListener("submit", async event => {
    event.preventDefault();
    const content = chatInput.value.trim();
    if (!content || !activeChatMatchId) return;
    const token = sessionStorage.getItem(sessionKey);
    const sendButton = document.querySelector("#send-chat-message");
    sendButton.disabled = true;
    chatStatus.textContent = "";
    try {
        await request(`/api/matches/${activeChatMatchId}/messages`, {
            method: "POST", token, body: {content}
        });
        chatInput.value = "";
        await loadChatMessages();
    } catch (error) {
        showRequestError(chatStatus, error, "Nu am putut trimite mesajul.");
    } finally {
        sendButton.disabled = false;
    }
});

reviewForm.addEventListener("submit", async event => {
    event.preventDefault();
    if (!activeReviewMatchId || !reviewForm.reportValidity()) return;
    const token = sessionStorage.getItem(sessionKey);
    const submitButton = document.querySelector("#submit-review");
    submitButton.disabled = true;
    reviewStatus.textContent = "";
    const formData = new FormData(reviewForm);
    try {
        await request(`/api/matches/${activeReviewMatchId}/reviews`, {
            method: "POST",
            token,
            body: {
                revieweeId: Number(formData.get("revieweeId")),
                rating: Number(formData.get("rating")),
                comment: formData.get("comment")
            }
        });
        reviewDialog.close();
        actionStatus.textContent = "Evaluarea a fost salvată. Mulțumim!";
        await loadMatches();
    } catch (error) {
        showRequestError(reviewStatus, error, "Nu am putut salva evaluarea. Încearcă din nou.",
            "Ai evaluat deja acest participant sau meciul nu este încă încheiat.");
        submitButton.disabled = false;
    }
});

document.querySelector("#close-chat").addEventListener("click", () => chatDialog.close());
chatDialog.addEventListener("close", () => {
    if (chatPollingTimer) clearInterval(chatPollingTimer);
    chatPollingTimer = null;
    activeChatMatchId = null;
});
document.querySelector("#cancel-review").addEventListener("click", () => reviewDialog.close());
document.querySelector("#close-review-history").addEventListener("click", () => reviewHistoryDialog.close());

for (const input of [filterSport, filterLevel, filterDateFrom, filterDateTo, filterDistance]) {
    input.addEventListener("input", applyMatchFilters);
    input.addEventListener("change", applyMatchFilters);
}
useLocationButton.addEventListener("click", useCurrentLocation);
clearFiltersButton.addEventListener("click", () => {
    filterSport.value = "";
    filterLevel.value = "";
    filterDateFrom.value = "";
    filterDateTo.value = "";
    filterDistance.value = "";
    filterNotice = "";
    applyMatchFilters();
});

sportSelect.addEventListener("change", () => {
    updateFieldOptions();
    loadSlots();
});
fieldOptions.addEventListener("change", loadSlots);
dateInput.addEventListener("change", loadSlots);
durationSelect.addEventListener("change", loadSlots);
slotOptions.addEventListener("change", updateSaveButton);
cancelEdit.addEventListener("click", () => {
    resetMatchForm();
    createStatus.textContent = "";
});

list.addEventListener("click", async event => {
    const button = event.target.closest("button[data-action]");
    if (!button) return;

    const matchId = button.closest(".match-card").dataset.matchId;
    const action = button.dataset.action;
    if (action === "chat") {
        await openMatchChat(matchId);
        return;
    }
    if (action === "review") {
        await openReviewForm(matchId);
        return;
    }
    if (action === "review-history") {
        await openReviewHistory(button.dataset.userId, button.dataset.userName);
        return;
    }
    if (action === "edit" || action === "delete") {
        const match = matchesById.get(matchId);
        if (formFields.disabled || String(match?.organizerId) !== String(currentUser.id)) return;
        if (action === "edit") {
            editMatch(match);
        } else if (match.startTime > bookingNow()) {
            deletingMatchId = matchId;
            deleteStatus.textContent = "";
            confirmDelete.hidden = false;
            deleteDialog.showModal();
        } else {
            button.hidden = true;
        }
        return;
    }

    const token = sessionStorage.getItem(sessionKey);
    if (!token) {
        goToLogin();
        return;
    }

    actionStatus.textContent = "";
    button.disabled = true;
    try {
        if (action === "join") {
            await request(`/api/matches/${matchId}/participants/me`, {method: "POST", token});
            actionStatus.textContent = "Te-ai înscris la meci.";
        } else {
            await request(`/api/matches/${matchId}/participants/me`, {method: "DELETE", token});
            actionStatus.textContent = "Te-ai retras de la meci.";
        }
        await loadMatches();
    } catch (error) {
        showRequestError(actionStatus, error, "Nu am putut actualiza înscrierea. Încearcă din nou.",
            "Meciul a început, s-a completat sau ești deja înscris.");
        if (browseAvailable && error.status === 409) await loadMatches();
    } finally {
        button.disabled = false;
    }
});

cancelDelete.addEventListener("click", () => deleteDialog.close());
deleteDialog.addEventListener("cancel", event => {
    if (confirmDelete.disabled) event.preventDefault();
});
deleteForm.addEventListener("submit", async event => {
    event.preventDefault();
    if (confirmDelete.disabled || confirmDelete.hidden) return;
    const matchId = deletingMatchId;
    const token = sessionStorage.getItem(sessionKey);
    confirmDelete.disabled = true;
    cancelDelete.disabled = true;
    deleteStatus.textContent = "";
    try {
        await request(`/api/matches/${matchId}`, {method: "DELETE", token});
        deleteDialog.close();
        if (String(editingMatch?.id) === matchId) {
            resetMatchForm();
            createStatus.textContent = "";
        } else {
            loadSlots();
        }
        actionStatus.textContent = "Meciul a fost șters.";
        await loadMatches();
    } catch (error) {
        showRequestError(deleteStatus, error, "Nu am putut șterge meciul. Încearcă din nou.", startedDeleteNotice);
        if (error.status === 409) {
            confirmDelete.hidden = true;
            await loadMatches();
        }
    } finally {
        confirmDelete.disabled = false;
        cancelDelete.disabled = false;
    }
});

document.querySelector("#sign-out").addEventListener("click", () => goToLogin());
retry.addEventListener("click", loadMatches);
if (browseAvailable || browseMine) {
    const pageTitle = browseMine ? "Meciurile mele" : "Meciuri disponibile";
    document.title = `SportBuddy | ${pageTitle}`;
    document.querySelector("#matches-heading").textContent = pageTitle;
    document.querySelector("#all-matches-tab").removeAttribute("aria-current");
    document.querySelector(browseMine ? "#my-matches-tab" : "#available-matches-tab").setAttribute("aria-current", "page");
    matchFormSection.hidden = true;
    feedHeading.textContent = browseMine ? categoryDetails.upcoming.title : "Înscrieri deschise";
}
if (browseMine) {
    document.querySelector("#match-filters").hidden = true;
    matchCategories.hidden = false;
    matchCategories.addEventListener("click", event => {
        const button = event.target.closest("button[data-category]");
        if (!button) return;
        selectedCategory = button.dataset.category;
        actionStatus.textContent = "";
        renderMyMatches();
    });
}
if (!browseAvailable) {
    setInterval(hideStartedMatchDeleteActions, 1000);
}
dateInput.min = bookingDate.format(new Date());
loadMatches();
