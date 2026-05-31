const API = {
    SEARCH: '/api/search',
    BOOKING: '/api/booking',
    PAYMENT: '/api/payment',
    USER: '/api/user'
};

let currentUser = null;
let selectedTrainId = null;
let selectedTrainDisplay = null;
let passengerCount = 0;
let debounceTimer;

// --- DOM Elements ---
const authSection = document.getElementById('auth-section');
const authStatus = document.getElementById('auth-status');
const loginForm = document.getElementById('login-form');
const registerForm = document.getElementById('register-form');
const loginTab = document.getElementById('login-tab');
const registerTab = document.getElementById('register-tab');
const loginError = document.getElementById('login-error');
const registerError = document.getElementById('register-error');
const registerSuccess = document.getElementById('register-success');

const searchSection = document.getElementById('search-section');
const searchForm = document.getElementById('search-form');
const fromInput = document.getElementById('from-station');
const toInput = document.getElementById('to-station');
const fromSuggestions = document.getElementById('from-suggestions');
const toSuggestions = document.getElementById('to-suggestions');
const fromStationId = document.getElementById('from-station-id');
const toStationId = document.getElementById('to-station-id');

const resultsSection = document.getElementById('results-section');
const trainsBody = document.getElementById('trains-body');
const availabilitySection = document.getElementById('availability-section');
const availabilityBody = document.getElementById('availability-body');

const bookingSection = document.getElementById('booking-section');
const bookingForm = document.getElementById('booking-form');
const bookingInfo = document.getElementById('booking-info');
const passengersContainer = document.getElementById('passengers-container');
const addPassengerBtn = document.getElementById('add-passenger-btn');

const paymentSection = document.getElementById('payment-section');
const paymentStatus = document.getElementById('payment-status');

const bookingResultSection = document.getElementById('booking-result-section');
const bookingResult = document.getElementById('booking-result');

const myBookingsSection = document.getElementById('my-bookings-section');
const myBookingsContainer = document.getElementById('my-bookings-container');

// --- Auth: Tab Switching ---
loginTab.addEventListener('click', () => {
    loginTab.classList.add('active');
    registerTab.classList.remove('active');
    loginForm.classList.remove('hidden');
    registerForm.classList.add('hidden');
    hideMessages();
});

registerTab.addEventListener('click', () => {
    registerTab.classList.add('active');
    loginTab.classList.remove('active');
    registerForm.classList.remove('hidden');
    loginForm.classList.add('hidden');
    hideMessages();
});

function hideMessages() {
    loginError.classList.add('hidden');
    registerError.classList.add('hidden');
    registerSuccess.classList.add('hidden');
}

// --- Auth: Login ---
loginForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    hideMessages();

    const userName = document.getElementById('login-username').value.trim();
    const password = document.getElementById('login-password').value;

    if (!userName || !password) {
        showError(loginError, 'Please fill all fields');
        return;
    }

    const res = await fetch(`${API.USER}/validate`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ userName, password })
    });

    if (!res.ok) {
        showError(loginError, 'Login failed. Server error.');
        return;
    }

    const user = await res.json();
    if (!user || !user.id) {
        showError(loginError, 'Invalid username or password');
        return;
    }

    onLoginSuccess(user);
});

// --- Auth: Register ---
registerForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    hideMessages();

    const firstName = document.getElementById('reg-firstname').value.trim();
    const lastName = document.getElementById('reg-lastname').value.trim();
    const age = parseInt(document.getElementById('reg-age').value);
    const gender = document.getElementById('reg-gender').value;
    const userName = document.getElementById('reg-username').value.trim();
    const password = document.getElementById('reg-password').value;

    if (!firstName || !lastName || !age || !userName || !password) {
        showError(registerError, 'Please fill all fields');
        return;
    }

    const res = await fetch(`${API.USER}/register`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ firstName, lastName, age, gender, userName, password })
    });

    if (!res.ok) {
        showError(registerError, 'Registration failed. Username may already exist.');
        return;
    }

    const user = await res.json();
    if (!user || !user.id) {
        showError(registerError, 'Registration failed');
        return;
    }

    registerSuccess.textContent = 'Registration successful! You can now login.';
    registerSuccess.classList.remove('hidden');
    registerForm.reset();
});

function onLoginSuccess(user) {
    currentUser = user;
    authSection.classList.add('hidden');
    searchSection.classList.remove('hidden');
    updateAuthStatus();
}

function updateAuthStatus() {
    authStatus.replaceChildren();
    if (currentUser) {
        const greeting = document.createElement('span');
        greeting.className = 'user-greeting';
        greeting.textContent = `Welcome, ${currentUser.firstName}`;
        authStatus.appendChild(greeting);

        const myBookingsBtn = document.createElement('button');
        myBookingsBtn.textContent = 'My Bookings';
        myBookingsBtn.addEventListener('click', showMyBookings);
        authStatus.appendChild(myBookingsBtn);

        const logoutBtn = document.createElement('button');
        logoutBtn.textContent = 'Logout';
        logoutBtn.addEventListener('click', logout);
        authStatus.appendChild(logoutBtn);
    }
}

function logout() {
    currentUser = null;
    authStatus.replaceChildren();
    authSection.classList.remove('hidden');
    searchSection.classList.add('hidden');
    resultsSection.classList.add('hidden');
    availabilitySection.classList.add('hidden');
    bookingSection.classList.add('hidden');
    paymentSection.classList.add('hidden');
    bookingResultSection.classList.add('hidden');
    myBookingsSection.classList.add('hidden');
    loginForm.reset();
    registerForm.reset();
    hideMessages();
}

function showError(el, msg) {
    el.textContent = msg;
    el.classList.remove('hidden');
}

// --- Station Autocomplete ---
function debounce(fn, delay) {
    return function (...args) {
        clearTimeout(debounceTimer);
        debounceTimer = setTimeout(() => fn(...args), delay);
    };
}

async function fetchStations(prefix) {
    if (prefix.length < 1) return [];
    const res = await fetch(`${API.SEARCH}/stations?prefix=${encodeURIComponent(prefix)}`);
    return res.json();
}

function setupAutocomplete(input, suggestionsEl, hiddenInput) {
    const search = debounce(async (prefix) => {
        const stations = await fetchStations(prefix);
        suggestionsEl.replaceChildren();
        if (stations.length === 0) {
            suggestionsEl.style.display = 'none';
            return;
        }
        stations.forEach(station => {
            const li = document.createElement('li');
            li.textContent = `${station.name} (${station.stationCode})`;
            li.addEventListener('click', () => {
                input.value = `${station.name} (${station.stationCode})`;
                hiddenInput.value = station.stationId;
                suggestionsEl.style.display = 'none';
            });
            suggestionsEl.appendChild(li);
        });
        suggestionsEl.style.display = 'block';
    }, 300);

    input.addEventListener('input', (e) => {
        hiddenInput.value = '';
        search(e.target.value);
    });

    document.addEventListener('click', (e) => {
        if (!input.contains(e.target) && !suggestionsEl.contains(e.target)) {
            suggestionsEl.style.display = 'none';
        }
    });
}

setupAutocomplete(fromInput, fromSuggestions, fromStationId);
setupAutocomplete(toInput, toSuggestions, toStationId);

// --- Search Trains ---
searchForm.addEventListener('submit', async (e) => {
    e.preventDefault();

    const from = fromStationId.value;
    const to = toStationId.value;
    const date = document.getElementById('journey-date').value;
    const category = document.getElementById('booking-category').value;

    if (!from || !to || !date) {
        alert('Please fill all fields');
        return;
    }

    const res = await fetch(
        `${API.SEARCH}/trains?fromStationId=${from}&toStationId=${to}&journeyDate=${date}&bookingCategory=${category}`
    );
    const trains = await res.json();

    trainsBody.replaceChildren();
    if (trains.length === 0) {
        const tr = document.createElement('tr');
        const td = document.createElement('td');
        td.colSpan = 3;
        td.textContent = 'No trains found for this route/date';
        tr.appendChild(td);
        trainsBody.appendChild(tr);
    } else {
        trains.forEach(train => trainsBody.appendChild(createTrainRow(train)));
    }

    resultsSection.classList.remove('hidden');
    availabilitySection.classList.add('hidden');
    bookingSection.classList.add('hidden');
    paymentSection.classList.add('hidden');
    bookingResultSection.classList.add('hidden');
});

function createTrainRow(train) {
    const tr = document.createElement('tr');

    const tdNumber = document.createElement('td');
    tdNumber.textContent = `${train.trainNumberUp} / ${train.trainNumberDown}`;
    tr.appendChild(tdNumber);

    const tdName = document.createElement('td');
    tdName.textContent = train.name;
    tr.appendChild(tdName);

    const tdAction = document.createElement('td');
    const btn = document.createElement('button');
    btn.className = 'btn-small';
    btn.textContent = 'Check';
    btn.dataset.trainId = train.id;
    btn.dataset.trainDisplay = `${train.trainNumberUp} / ${train.trainNumberDown} - ${train.name}`;
    tdAction.appendChild(btn);
    tr.appendChild(tdAction);

    return tr;
}

// --- Check Availability ---
trainsBody.addEventListener('click', async (e) => {
    if (!e.target.matches('button')) return;

    selectedTrainId = e.target.dataset.trainId;
    selectedTrainDisplay = e.target.dataset.trainDisplay;
    const from = fromStationId.value;
    const to = toStationId.value;
    const date = document.getElementById('journey-date').value;

    const res = await fetch(
        `${API.SEARCH}/availability?trainId=${selectedTrainId}&fromStationId=${from}&toStationId=${to}&journeyDate=${date}`
    );
    const availability = await res.json();

    availabilityBody.replaceChildren();
    if (availability.length === 0) {
        const tr = document.createElement('tr');
        const td = document.createElement('td');
        td.colSpan = 3;
        td.textContent = 'No availability data';
        tr.appendChild(td);
        availabilityBody.appendChild(tr);
    } else {
        availability.forEach(item => availabilityBody.appendChild(createAvailabilityRow(item)));
    }

    availabilitySection.classList.remove('hidden');
    bookingSection.classList.add('hidden');
    paymentSection.classList.add('hidden');
    bookingResultSection.classList.add('hidden');
});

function createAvailabilityRow(item) {
    const tr = document.createElement('tr');
    const available = item.perCategoryAvailability.availableCapacity;
    const waitlist = item.perCategoryAvailability.waitlistCount;

    const tdCategory = document.createElement('td');
    tdCategory.textContent = item.perCategoryAvailability.category;
    tr.appendChild(tdCategory);

    const tdSeats = document.createElement('td');
    if (available > 0) {
        tdSeats.textContent = `${available} available`;
    } else {
        tdSeats.textContent = `WL ${waitlist}`;
        tdSeats.style.color = '#e67e22';
    }
    tr.appendChild(tdSeats);

    const tdBook = document.createElement('td');
    const btn = document.createElement('button');
    btn.className = 'btn-small';
    btn.textContent = available > 0 ? 'Book' : 'Book (WL)';
    btn.addEventListener('click', () => openBookingForm(item.perCategoryAvailability.category));
    tdBook.appendChild(btn);
    tr.appendChild(tdBook);

    return tr;
}

// --- Booking Form ---
function openBookingForm(coachType) {
    bookingInfo.replaceChildren();
    const infoText = document.createElement('span');
    infoText.textContent = `Train: ${selectedTrainDisplay} | Coach: ${coachType} | ` +
        `${fromInput.value} → ${toInput.value} | Date: ${document.getElementById('journey-date').value}`;
    bookingInfo.appendChild(infoText);
    bookingInfo.dataset.coachType = coachType;

    passengersContainer.replaceChildren();
    passengerCount = 0;
    addPassenger();

    bookingSection.classList.remove('hidden');
    paymentSection.classList.add('hidden');
    bookingResultSection.classList.add('hidden');
    bookingSection.scrollIntoView({ behavior: 'smooth' });
}

function addPassenger() {
    passengersContainer.appendChild(createPassengerCard(passengerCount));
    passengerCount++;
}

addPassengerBtn.addEventListener('click', addPassenger);

function createPassengerCard(index) {
    const card = document.createElement('div');
    card.className = 'passenger-card';
    card.dataset.index = index;

    const title = document.createElement('h4');
    title.textContent = `Passenger ${index + 1}`;
    card.appendChild(title);

    const removeBtn = document.createElement('button');
    removeBtn.type = 'button';
    removeBtn.className = 'remove-passenger';
    removeBtn.textContent = 'X';
    removeBtn.addEventListener('click', () => {
        card.remove();
        renumberPassengers();
    });
    card.appendChild(removeBtn);

    const row1 = document.createElement('div');
    row1.className = 'form-row';

    const firstNameGroup = createFormField('First Name', 'text', `p-${index}-fn`);
    const lastNameGroup = createFormField('Last Name', 'text', `p-${index}-ln`);
    row1.appendChild(firstNameGroup);
    row1.appendChild(lastNameGroup);
    card.appendChild(row1);

    const row2 = document.createElement('div');
    row2.className = 'form-row';

    const ageGroup = createFormField('Age', 'number', `p-${index}-age`);
    ageGroup.querySelector('input').min = '1';
    ageGroup.querySelector('input').max = '120';

    const genderGroup = createSelectField('Gender', `p-${index}-gender`, [
        { value: 'M', label: 'Male' },
        { value: 'F', label: 'Female' }
    ]);

    const seatGroup = createSelectField('Seat Preference', `p-${index}-seat`, [
        { value: 'LOWER', label: 'Lower' },
        { value: 'UPPER', label: 'Upper' },
        { value: 'SIDE_LOWER', label: 'Side Lower' },
        { value: 'SIDE_UPPER', label: 'Side Upper' }
    ]);

    row2.appendChild(ageGroup);
    row2.appendChild(genderGroup);
    row2.appendChild(seatGroup);
    card.appendChild(row2);

    return card;
}

function createFormField(labelText, type, name) {
    const group = document.createElement('div');
    group.className = 'form-group';
    const label = document.createElement('label');
    label.textContent = labelText;
    const input = document.createElement('input');
    input.type = type;
    input.name = name;
    input.required = true;
    group.appendChild(label);
    group.appendChild(input);
    return group;
}

function createSelectField(labelText, name, options) {
    const group = document.createElement('div');
    group.className = 'form-group';
    const label = document.createElement('label');
    label.textContent = labelText;
    const select = document.createElement('select');
    select.name = name;
    options.forEach(opt => {
        const option = document.createElement('option');
        option.value = opt.value;
        option.textContent = opt.label;
        select.appendChild(option);
    });
    group.appendChild(label);
    group.appendChild(select);
    return group;
}

function renumberPassengers() {
    const cards = passengersContainer.querySelectorAll('.passenger-card');
    cards.forEach((card, i) => {
        card.querySelector('h4').textContent = `Passenger ${i + 1}`;
    });
    passengerCount = cards.length;
}

// --- Step Indicator Helper ---
function addStep(container, text, status) {
    const step = document.createElement('div');
    step.className = `step-indicator ${status}`;
    step.textContent = text;
    container.appendChild(step);
}

// --- Booking Flow: Hold -> Pay -> Book ---
bookingForm.addEventListener('submit', async (e) => {
    e.preventDefault();

    const coachType = bookingInfo.dataset.coachType;
    const cards = passengersContainer.querySelectorAll('.passenger-card');

    if (cards.length === 0) {
        alert('Please add at least one passenger');
        return;
    }

    const passengers = [];
    for (const card of cards) {
        const idx = card.dataset.index;
        const firstName = card.querySelector(`[name="p-${idx}-fn"]`).value.trim();
        const lastName = card.querySelector(`[name="p-${idx}-ln"]`).value.trim();
        const age = parseInt(card.querySelector(`[name="p-${idx}-age"]`).value);
        const gender = card.querySelector(`[name="p-${idx}-gender"]`).value;
        const seatType = card.querySelector(`[name="p-${idx}-seat"]`).value;

        if (!firstName || !lastName || !age) {
            alert('Please fill all passenger details');
            return;
        }

        passengers.push({ firstName, lastName, age, gender, coachType, preferredSeatType: seatType });
    }

    const paymentMode = document.getElementById('payment-mode').value;
    const journeyDate = document.getElementById('journey-date').value;
    const bookingCategory = document.getElementById('booking-category').value;

    bookingSection.classList.add('hidden');
    paymentSection.classList.remove('hidden');
    bookingResultSection.classList.add('hidden');
    paymentStatus.replaceChildren();

    const processingText = document.createElement('p');
    processingText.className = 'processing-text';
    processingText.textContent = 'Processing your booking...';
    paymentStatus.appendChild(processingText);

    // Step 1: Hold Seats
    addStep(paymentStatus, 'Requesting seat hold...', '');

    const holdPayload = {
        userId: currentUser.id,
        trainId: selectedTrainId,
        fromStation: fromStationId.value,
        toStation: toStationId.value,
        journeyDate,
        bookingCategory,
        passengers
    };

    let holdRes = await fetch(`${API.BOOKING}/hold`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(holdPayload)
    });
    let holdResult = await holdRes.json();

    // Handle tatkal waiting room (202 = queued)
    if (holdRes.status === 202) {
        const waitroomId = holdResult.waitroomId;
        addStep(paymentStatus, `In queue - position ${holdResult.position + 1}`, 'done');
        addStep(paymentStatus, 'Waiting for your turn...', '');

        const MAX_POLL_ATTEMPTS = 120;
        let ready = false;
        for (let i = 0; i < MAX_POLL_ATTEMPTS; i++) {
            await new Promise(resolve => setTimeout(resolve, 2000));

            const statusRes = await fetch(`${API.BOOKING}/hold/status?waitroomId=${encodeURIComponent(waitroomId)}`);
            const statusResult = await statusRes.json();

            if (statusResult.status === 'READY') {
                addStep(paymentStatus, 'Your turn! Confirming hold...', 'done');
                ready = true;
                break;
            }

            const lastStep = paymentStatus.querySelector('.step-indicator:last-child');
            if (lastStep && !lastStep.classList.contains('done')) {
                lastStep.textContent = `Waiting for your turn... (${statusResult.position} ahead)`;
            }
        }

        if (!ready) {
            addStep(paymentStatus, 'Timed out waiting in queue. Please try again.', 'failed');
            return;
        }

        // Confirm the hold now that we're ready
        holdRes = await fetch(`${API.BOOKING}/hold/confirm`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(holdPayload)
        });
        holdResult = await holdRes.json();
    }

    // Handle direct hold responses (200, 503, 409)
    if (!holdRes.ok && holdRes.status !== 200) {
        if (holdRes.status === 503 && holdResult.retryable) {
            addStep(paymentStatus, 'Seats busy, retrying...', '');
            const MAX_HOLD_RETRIES = 3;
            for (let attempt = 1; attempt <= MAX_HOLD_RETRIES; attempt++) {
                const retryAfter = parseInt(holdRes.headers.get('Retry-After') || '2');
                await new Promise(resolve => setTimeout(resolve, retryAfter * 1000));

                holdRes = await fetch(`${API.BOOKING}/hold`, {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(holdPayload)
                });
                holdResult = await holdRes.json();

                if (holdRes.ok) break;

                if (holdRes.status === 503 && holdResult.retryable && attempt < MAX_HOLD_RETRIES) {
                    addStep(paymentStatus, `Seats busy, retrying... (attempt ${attempt + 1}/${MAX_HOLD_RETRIES})`, '');
                    continue;
                }

                addStep(paymentStatus, `Hold failed: ${holdResult.message || 'Seats unavailable'}`, 'failed');
                return;
            }

            if (!holdRes.ok) {
                addStep(paymentStatus, `Hold failed after retries: ${holdResult.message || 'Seats unavailable'}`, 'failed');
                return;
            }
        } else {
            addStep(paymentStatus, `Hold failed: ${holdResult.message || 'Seats unavailable'}`, 'failed');
            return;
        }
    }

    if (!holdResult.seatHoldId) {
        addStep(paymentStatus, `Hold failed: ${holdResult.message || 'Unknown error'}`, 'failed');
        return;
    }

    if (holdResult.waitlisted) {
        addStep(paymentStatus, holdResult.message || `Waitlisted at WL ${holdResult.waitlistNumber}`, 'done');
    } else {
        addStep(paymentStatus, 'Seats held successfully', 'done');
    }
    const holdGroupId = holdResult.seatHoldId;

    // Step 2: Initiate Payment
    addStep(paymentStatus, 'Processing payment...', '');

    const amount = passengers.length * 500;
    const payRes = await fetch(`${API.PAYMENT}/initiate`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            userId: currentUser.id,
            holdId: holdGroupId,
            amount,
            paymentMode,
            paymentGateway: 'MOCK_GATEWAY'
        })
    });
    const payResult = await payRes.json();

    if (payResult.status !== 'SUCCESS') {
        addStep(paymentStatus, `Payment failed: ${payResult.message || 'Declined'}`, 'failed');
        addStep(paymentStatus, 'Seats released. Please try again.', 'failed');
        return;
    }

    addStep(paymentStatus, `Payment successful (${payResult.transactionId})`, 'done');

    // Step 3: Confirm Booking
    addStep(paymentStatus, 'Confirming booking...', '');

    const bookingPassengers = passengers.map(p => ({
        firstName: p.firstName,
        lastName: p.lastName,
        age: p.age,
        gender: p.gender,
        coachType: p.coachType
    }));

    const bookRes = await fetch(API.BOOKING, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            userId: currentUser.id,
            seatHoldId: holdGroupId,
            transactionId: payResult.transactionId,
            paidAmount: amount,
            trainId: selectedTrainId,
            fromStation: fromStationId.value,
            toStation: toStationId.value,
            journeyDate,
            bookingCategory,
            passengers: bookingPassengers
        })
    });
    const bookResult = await bookRes.json();

    if (bookResult.status === 'SUCCESS') {
        addStep(paymentStatus, 'Booking confirmed!', 'done');
        showBookingResult(bookResult);
    } else {
        addStep(paymentStatus, `Booking failed: ${bookResult.errMessage || 'Unknown error'}`, 'failed');
        if (bookResult.errMessage && bookResult.errMessage.includes('refunded')) {
            addStep(paymentStatus, 'Payment has been refunded.', '');
        }
    }
});

function showBookingResult(result) {
    bookingResult.replaceChildren();

    const statusEl = document.createElement('p');
    statusEl.className = 'result-success';
    statusEl.textContent = `Booking Confirmed! ID: ${result.bookingId}`;
    bookingResult.appendChild(statusEl);

    if (result.seatBookingStatus && result.seatBookingStatus.length > 0) {
        const table = document.createElement('table');
        const thead = document.createElement('thead');
        const headRow = document.createElement('tr');
        ['Passenger', 'Seat No.', 'Coach'].forEach(text => {
            const th = document.createElement('th');
            th.textContent = text;
            headRow.appendChild(th);
        });
        thead.appendChild(headRow);
        table.appendChild(thead);

        const tbody = document.createElement('tbody');
        result.seatBookingStatus.forEach(seat => {
            const tr = document.createElement('tr');
            const tdName = document.createElement('td');
            tdName.textContent = seat.passenger
                ? `${seat.passenger.firstName} ${seat.passenger.lastName}`
                : '-';
            const tdSeat = document.createElement('td');
            tdSeat.textContent = seat.seatNumber || '-';
            const tdCoach = document.createElement('td');
            tdCoach.textContent = seat.coachId || '-';
            tr.appendChild(tdName);
            tr.appendChild(tdSeat);
            tr.appendChild(tdCoach);
            tbody.appendChild(tr);
        });
        table.appendChild(tbody);
        bookingResult.appendChild(table);
    }

    bookingResultSection.classList.remove('hidden');
    bookingResultSection.scrollIntoView({ behavior: 'smooth' });
}

// --- My Bookings ---
async function showMyBookings() {
    searchSection.classList.add('hidden');
    resultsSection.classList.add('hidden');
    availabilitySection.classList.add('hidden');
    bookingSection.classList.add('hidden');
    paymentSection.classList.add('hidden');
    bookingResultSection.classList.add('hidden');
    myBookingsSection.classList.remove('hidden');
    myBookingsContainer.replaceChildren();

    const backBtn = document.createElement('button');
    backBtn.className = 'btn-secondary';
    backBtn.textContent = 'Back to Search';
    backBtn.addEventListener('click', () => {
        myBookingsSection.classList.add('hidden');
        searchSection.classList.remove('hidden');
    });
    myBookingsContainer.appendChild(backBtn);

    const res = await fetch(`${API.BOOKING}/my-bookings?userId=${currentUser.id}`);
    const bookings = await res.json();

    if (bookings.length === 0) {
        const empty = document.createElement('p');
        empty.textContent = 'No bookings found.';
        myBookingsContainer.appendChild(empty);
        return;
    }

    bookings.forEach(booking => {
        const card = document.createElement('div');
        card.className = 'booking-card';

        const header = document.createElement('div');
        header.className = 'booking-card-header';

        const trainInfo = document.createElement('span');
        trainInfo.textContent = `${booking.trainNumberUp} - ${booking.trainName}`;
        header.appendChild(trainInfo);

        const dateInfo = document.createElement('span');
        dateInfo.textContent = booking.journeyDate;
        header.appendChild(dateInfo);

        card.appendChild(header);

        const route = document.createElement('div');
        route.className = 'booking-card-route';
        route.textContent = `${booking.fromStation} → ${booking.toStation} | ${booking.coachType} | ${booking.bookingType}`;
        card.appendChild(route);

        const table = document.createElement('table');
        const thead = document.createElement('thead');
        const headRow = document.createElement('tr');
        ['Passenger', 'Status', 'Seat', 'WL#', 'Action'].forEach(text => {
            const th = document.createElement('th');
            th.textContent = text;
            headRow.appendChild(th);
        });
        thead.appendChild(headRow);
        table.appendChild(thead);

        const tbody = document.createElement('tbody');
        booking.passengers.forEach(p => {
            const tr = document.createElement('tr');

            const tdName = document.createElement('td');
            tdName.textContent = `${p.firstName} ${p.lastName}`;
            tr.appendChild(tdName);

            const tdStatus = document.createElement('td');
            tdStatus.textContent = p.status;
            if (p.status === 'CONFIRMED') tdStatus.style.color = '#27ae60';
            if (p.status === 'WAITLIST') tdStatus.style.color = '#e67e22';
            if (p.status === 'CANCELLED') tdStatus.style.color = '#c0392b';
            tr.appendChild(tdStatus);

            const tdSeat = document.createElement('td');
            tdSeat.textContent = p.seatNumber || '-';
            tr.appendChild(tdSeat);

            const tdWl = document.createElement('td');
            tdWl.textContent = p.waitlistNumber || '-';
            tr.appendChild(tdWl);

            const tdAction = document.createElement('td');
            if (p.status === 'CONFIRMED' || p.status === 'WAITLIST') {
                const cancelBtn = document.createElement('button');
                cancelBtn.className = 'btn-small';
                cancelBtn.style.background = '#c0392b';
                cancelBtn.textContent = 'Cancel';
                cancelBtn.addEventListener('click', () => cancelPassenger(booking.bookingId, p.bookingDetailId));
                tdAction.appendChild(cancelBtn);
            } else {
                tdAction.textContent = '-';
            }
            tr.appendChild(tdAction);

            tbody.appendChild(tr);
        });
        table.appendChild(tbody);
        card.appendChild(table);

        const amount = document.createElement('div');
        amount.className = 'booking-card-amount';
        amount.textContent = `Total: ₹${booking.bookingAmount}`;
        card.appendChild(amount);

        myBookingsContainer.appendChild(card);
    });

    myBookingsSection.scrollIntoView({ behavior: 'smooth' });
}

async function cancelPassenger(bookingId, bookingDetailId) {
    if (!confirm('Are you sure you want to cancel this passenger?')) return;

    const res = await fetch(`${API.BOOKING}/cancel`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            userId: currentUser.id,
            bookingId,
            bookingDetailIds: [bookingDetailId]
        })
    });
    const result = await res.json();

    if (res.ok) {
        alert(`Cancelled. Refund of ₹${result.refundAmount} in progress.`);
        showMyBookings();
    } else {
        alert(`Cancel failed: ${result.message}`);
    }
}
