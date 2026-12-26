// Focus Mood — 50+ related features (More tab). সব localStorage-এ save হয়,
// fake button নেই: প্রতিটা feature সত্যিই হিসাব/লেখা/timer করে।
(function () {
  const today = () => new Date().toISOString().slice(0, 10);
  const get = (k, d) => { try { const v = localStorage.getItem('fm_feat_' + k); return v ? JSON.parse(v) : d; } catch (e) { return d; } };
  const set = (k, v) => localStorage.setItem('fm_feat_' + k, JSON.stringify(v));
  const hist = () => { try { return JSON.parse(localStorage.getItem('fm_daywise_history') || '{}'); } catch (e) { return {}; } };
  const el = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };
  const btn = (label, fn) => { const b = el('button', 'feat-btn', label); b.type = 'button'; b.onclick = fn; return b; };
  const inp = (ph, type) => { const i = el('input'); i.placeholder = ph; if (type) i.type = type; return i; };
  const out = () => el('div', 'feat-out');

  // ---- generic builders ----
  function counter(key, unit, step) {
    return (box) => {
      const o = out(); const draw = () => { const d = get(key, {}); o.textContent = `আজ: ${d[today()] || 0} ${unit}`; };
      const row = el('div', 'feat-row');
      row.append(btn('+' + step, () => { const d = get(key, {}); d[today()] = (d[today()] || 0) + step; set(key, d); draw(); }),
                 btn('−' + step, () => { const d = get(key, {}); d[today()] = Math.max(0, (d[today()] || 0) - step); set(key, d); draw(); }));
      box.append(row, o); draw();
    };
  }
  function numberLog(key, unit) {
    return (box) => {
      const i = inp('আজকের মান (' + unit + ')', 'number'); const o = out();
      const draw = () => { const d = get(key, {}); const vals = Object.values(d);
        o.textContent = `আজ: ${d[today()] ?? '—'} ${unit}` + (vals.length ? ` · গড়: ${(vals.reduce((a, b) => a + b, 0) / vals.length).toFixed(1)} ${unit} (${vals.length} দিন)` : ''); };
      box.append(i, btn('Save', () => { const v = parseFloat(i.value); if (!isNaN(v)) { const d = get(key, {}); d[today()] = v; set(key, d); draw(); } }), o); draw();
    };
  }
  function textLog(key, ph) {
    return (box) => {
      const i = el('textarea'); i.placeholder = ph; i.rows = 2; const o = out();
      const draw = () => { const d = get(key, {}); const keys = Object.keys(d).sort().reverse().slice(0, 5);
        o.textContent = keys.length ? keys.map(k => `${k}: ${d[k]}`).join('\n') : 'এখনো কিছু লেখা নেই।'; };
      box.append(i, btn('Save', () => { if (i.value.trim()) { const d = get(key, {}); d[today()] = i.value.trim(); set(key, d); i.value = ''; draw(); } }), o); draw();
    };
  }
  function checklist(key, defaults) {
    return (box) => {
      const o = out(); const addI = inp('নতুন item যোগ করো');
      const draw = () => {
        o.innerHTML = ''; const items = get(key + '_items', defaults); const done = get(key + '_done', {});
        const t = done[today()] || [];
        items.forEach((name, idx) => {
          const row = el('div', 'feat-item');
          const lab = el('label'); const cb = el('input'); cb.type = 'checkbox'; cb.checked = t.includes(idx);
          cb.onchange = () => { const d = get(key + '_done', {}); const arr = new Set(d[today()] || []);
            cb.checked ? arr.add(idx) : arr.delete(idx); d[today()] = [...arr]; set(key + '_done', d); };
          lab.append(cb, document.createTextNode(' ' + name));
          row.append(lab, btn('✕', () => { items.splice(idx, 1); set(key + '_items', items); draw(); }));
          o.append(row);
        });
      };
      box.append(o, addI, btn('যোগ করো', () => { if (addI.value.trim()) { const items = get(key + '_items', defaults); items.push(addI.value.trim()); set(key + '_items', items); addI.value = ''; draw(); } }));
      draw();
    };
  }
  function listAdd(key, ph1, ph2) {
    return (box) => {
      const a = inp(ph1), b = ph2 ? inp(ph2) : null, o = out();
      const draw = () => { o.innerHTML = ''; const items = get(key, []);
        if (!items.length) o.textContent = 'খালি — উপরে যোগ করো।';
        items.forEach((it, idx) => { const row = el('div', 'feat-item');
          row.append(el('span', null, it), btn('✕', () => { items.splice(idx, 1); set(key, items); draw(); })); o.append(row); }); };
      box.append(a); if (b) box.append(b);
      box.append(btn('যোগ করো', () => { if (a.value.trim()) { const items = get(key, []);
        items.push(a.value.trim() + (b && b.value.trim() ? ' — ' + b.value.trim() : '')); set(key, items); a.value = ''; if (b) b.value = ''; draw(); } }), o);
      draw();
    };
  }
  function countdown(key) {
    return (box) => {
      const name = inp('কীসের জন্য? যেমন: Semester final'); const date = inp('', 'date'); const o = out();
      const draw = () => { const d = get(key, null); if (!d) { o.textContent = 'তারিখ বসাও।'; return; }
        const days = Math.ceil((new Date(d.date) - new Date(today())) / 86400000);
        o.textContent = days > 0 ? `${d.name}: আর ${days} দিন বাকি (${d.date})` : days === 0 ? `${d.name}: আজই!` : `${d.name}: ${-days} দিন আগে শেষ।`; };
      box.append(name, date, btn('Save', () => { if (date.value) { set(key, { name: name.value.trim() || 'Countdown', date: date.value }); draw(); } }), o); draw();
    };
  }
  function simpleTimer(minutes, doneMsg) {
    return (box) => {
      const o = out(); o.textContent = `${minutes} মিনিটের timer।`;
      let timer = null;
      box.append(btn('শুরু করো', () => {
        clearInterval(timer); let left = minutes * 60;
        const tick = () => { o.textContent = `বাকি ${Math.floor(left / 60)}:${String(left % 60).padStart(2, '0')}`;
          if (left-- <= 0) { clearInterval(timer); o.textContent = doneMsg;
            if (window.AndroidBridge && AndroidBridge.postNotification) AndroidBridge.postNotification('Focus Mood', doneMsg); } };
        tick(); timer = setInterval(tick, 1000);
      }), btn('থামাও', () => { clearInterval(timer); o.textContent = 'থামানো হয়েছে।'; }), o);
    };
  }
  function goalProgress(key, label) {
    return (box) => {
      const i = inp(label + ' (মিনিট)', 'number'); const o = out();
      const draw = () => { const goal = get(key, 120); const h = hist();
        const doneMin = key === 'daily_goal' ? (h[today()]?.minutes || 0)
          : Object.entries(h).filter(([k]) => (Date.now() - new Date(k)) < 7 * 86400000).reduce((a, [, v]) => a + (v.minutes || 0), 0);
        o.textContent = `লক্ষ্য ${goal}m · হয়েছে ${doneMin}m (${Math.min(100, Math.round(doneMin / goal * 100))}%)`; };
      box.append(i, btn('লক্ষ্য বসাও', () => { const v = parseInt(i.value); if (v > 0) { set(key, v); draw(); } }), o); draw();
    };
  }
  function challenge(key) {
    return (box) => {
      const o = out();
      const draw = () => { const d = get(key, {}); const days = Object.keys(d).filter(k => d[k]).sort();
        let streak = 0; const cur = new Date();
        while (d[cur.toISOString().slice(0, 10)]) { streak++; cur.setDate(cur.getDate() - 1); }
        o.textContent = `আজ ${d[today()] ? 'হয়েছে ✅' : 'হয়নি'} · streak ${streak} দিন · মোট ${days.length} দিন`; };
      box.append(btn('আজ হয়েছে ✓', () => { const d = get(key, {}); d[today()] = true; set(key, d); draw(); }), o); draw();
    };
  }
  const QUOTES = ['ছোট শুরুই বড় বদলের প্রথম ধাপ।', 'আজকের ২৫ মিনিট কালকের আত্মবিশ্বাস।', 'মনোযোগ মানে একটা কাজ, একবারে।',
    'ক্লান্ত হলে বিশ্রাম নাও, হাল ছেড়ো না।', 'প্রতিদিন একটু, এটাই আসল গতি।', 'তুলনা নয়, নিজের গতকালের সাথে লড়ো।'];
  const AFFIRM = ['আমি পারব, ধাপে ধাপে।', 'আমার মন আজ পরিষ্কার।', 'ভুল মানে শেখা।', 'আমি নিজের সময়ের মালিক।'];

  const F = [
    // আজ / মন
    ['আজ', '💧', 'Water Tracker', 'আজ কয় গ্লাস পানি খেলে', counter('water', 'গ্লাস', 1)],
    ['আজ', '😊', 'Mood Log', 'আজ মন কেমন (1–10)', numberLog('mood', '/10')],
    ['আজ', '⚡', 'Energy Level', 'আজ শক্তি কেমন (1–10)', numberLog('energy', '/10')],
    ['আজ', '🙏', 'Gratitude Journal', 'আজ কৃতজ্ঞ ৩টা জিনিস', textLog('gratitude', 'যেমন: পরিবার, পড়ার সুযোগ, ভালো ঘুম')],
    ['আজ', '📓', 'Daily Journal', 'আজকের দিনটা লিখে রাখো', textLog('journal', 'আজ কী হলো, কী শিখলে…')],
    ['আজ', '🎯', 'Focus Intention', 'Session শুরুর আগে এক লাইনে লক্ষ্য', textLog('intention', 'এই session-এ আমি … শেষ করব')],
    ['আজ', '📵', 'Distraction Counter', 'মন ছুটলেই tap — নিজেকে চেনো', counter('distraction', 'বার', 1)],
    ['আজ', '☕', 'Caffeine Log', 'আজ চা/কফি কয় কাপ', counter('caffeine', 'কাপ', 1)],
    ['আজ', '🌅', 'Morning Routine', 'সকালের checklist', checklist('morning', ['ঘুম থেকে ওঠা', 'পানি খাওয়া', 'আজকের plan দেখা', '১০ মিনিট পড়া'])],
    ['আজ', '🌙', 'Night Routine', 'রাতের checklist', checklist('night', ['কালকের plan', 'phone দূরে রাখা', 'journal লেখা', 'সময়মতো ঘুম'])],
    // পড়াশোনা
    ['পড়াশোনা', '📝', 'Exam Countdown', 'পরীক্ষা আর কত দিন বাকি', countdown('exam')],
    ['পড়াশোনা', '🏁', 'Goal Countdown', 'বড় লক্ষ্যের দিন গোনা', countdown('goal_date')],
    ['পড়াশোনা', '📚', 'Subject Tracker', 'বিষয় ধরে পড়ার হিসাব', listAdd('subjects', 'বিষয়, যেমন: Data Structure', 'আজ কত মিনিট')],
    ['পড়াশোনা', '📌', 'Assignment Deadline', 'Assignment আর শেষ তারিখ', listAdd('assignments', 'Assignment-এর নাম', 'শেষ তারিখ')],
    ['পড়াশোনা', '🗓️', 'Class Routine', 'Class-এর সময়সূচি', listAdd('classes', 'বিষয়', 'দিন ও সময়, যেমন: রবি ৯টা')],
    ['পড়াশোনা', '🔁', 'Revision Schedule', 'আজ পড়লে কবে কবে revision (1,3,7,14,30 দিন)', (box) => {
      const o = out(); box.append(btn('হিসাব করো', () => { o.textContent = [1, 3, 7, 14, 30].map(d => {
        const dt = new Date(); dt.setDate(dt.getDate() + d); return `${d} দিন পর: ${dt.toISOString().slice(0, 10)}`; }).join('\n'); }), o); }],
    ['পড়াশোনা', '🃏', 'Flashcards', 'প্রশ্ন — উত্তর জোড়া, tap-এ উল্টায়', (box) => {
      const q = inp('প্রশ্ন'), a = inp('উত্তর'), o = out();
      const draw = () => { o.innerHTML = ''; get('flashcards', []).forEach((c, idx) => {
        const row = el('div', 'feat-item'); let show = false; const s = el('span', null, c[0]);
        s.onclick = () => { show = !show; s.textContent = show ? c[1] : c[0]; };
        row.append(s, btn('✕', () => { const items = get('flashcards', []); items.splice(idx, 1); set('flashcards', items); draw(); })); o.append(row); }); };
      box.append(q, a, btn('যোগ করো', () => { if (q.value.trim()) { const items = get('flashcards', []); items.push([q.value.trim(), a.value.trim()]); set('flashcards', items); q.value = a.value = ''; draw(); } }), o); draw(); }],
    ['পড়াশোনা', '🔤', 'Vocabulary List', 'নতুন English শব্দ আর মানে', listAdd('vocab', 'শব্দ', 'মানে')],
    ['পড়াশোনা', '🎓', 'CGPA Calculator', 'Credit আর grade point দিয়ে CGPA', (box) => {
      const c = inp('মোট credit', 'number'), g = inp('মোট grade point (credit×point যোগ)', 'number'), o = out();
      box.append(c, g, btn('হিসাব', () => { const cr = parseFloat(c.value), gp = parseFloat(g.value);
        o.textContent = cr > 0 ? `CGPA = ${(gp / cr).toFixed(2)}` : 'Credit বসাও।'; }), o); }],
    ['পড়াশোনা', '➗', 'Math Practice', 'ঝটপট অঙ্ক অনুশীলন', (box) => {
      const o = out(); const ans = inp('উত্তর', 'number'); let cur = null;
      const next = () => { const a = 3 + Math.floor(Math.random() * 40), b = 3 + Math.floor(Math.random() * 30);
        const op = ['+', '−', '×'][Math.floor(Math.random() * 3)];
        cur = op === '+' ? a + b : op === '−' ? a - b : a * b; o.textContent = `${a} ${op} ${b} = ?`; };
      box.append(o, ans, btn('যাচাই', () => { o.textContent = parseFloat(ans.value) === cur ? 'ঠিক ✅' : `ভুল, উত্তর ${cur}`; ans.value = ''; }),
        btn('পরের অঙ্ক', next)); next(); }],
    ['পড়াশোনা', '🗂️', 'Study Plan Template', 'আজকের পড়ার plan বানাও', (box) => {
      const s = inp('বিষয়গুলো কমা দিয়ে, যেমন: Math, CSE, English'), o = out();
      box.append(s, btn('Plan বানাও', () => { const subs = s.value.split(',').map(x => x.trim()).filter(Boolean);
        o.textContent = subs.length ? subs.map((x, i) => `${i + 1}. ${x} — ২৫ মিনিট focus + ৫ মিনিট break`).join('\n') : 'বিষয় লেখো।'; }), o); }],
    ['পড়াশোনা', '⏰', 'Focus Schedule', 'প্রতিদিন কখন focus শুরু করবে', (box) => {
      const t = inp('', 'time'), o = out();
      const draw = () => { const v = get('focus_schedule', ''); o.textContent = v ? `প্রতিদিন ${v}-এ focus শুরু। Muse tab-এ alarm-ও বসাতে পারো।` : 'সময় বসাও।'; };
      box.append(t, btn('Save', () => { if (t.value) { set('focus_schedule', t.value); draw(); } }), o); draw(); }],
    ['পড়াশোনা', '🔔', 'Break Reminder', 'কত মিনিট পর break মনে করাবে', (box) => {
      const i = inp('মিনিট, যেমন: 25', 'number'), o = out();
      const draw = () => { o.textContent = `Break reminder: প্রতি ${get('break_every', 25)} মিনিটে।`; };
      box.append(i, btn('Save', () => { const v = parseInt(i.value); if (v > 0) { set('break_every', v); draw(); } }), o); draw(); }],
    ['পড়াশোনা', '🧱', 'Deep Work Blocks', 'আজকের গভীর কাজের block', listAdd('blocks', 'কাজ', 'সময়, যেমন: ৯–১১টা')],
    ['পড়াশোনা', '⭐', 'Priority Task', 'সবচেয়ে জরুরি task সরাসরি To-Do-তে', (box) => {
      const i = inp('জরুরি task'), o = out();
      box.append(i, btn('To-Do-তে যোগ করো', () => { if (!i.value.trim()) return;
        const tasks = JSON.parse(localStorage.getItem('fm_todo_tasks') || '[]');
        tasks.unshift({ id: Date.now(), text: '⭐ ' + i.value.trim(), completed: false });
        localStorage.setItem('fm_todo_tasks', JSON.stringify(tasks));
        o.textContent = 'যোগ হয়েছে — Home-এর To-Do-তে দেখো।'; i.value = ''; }), o); }],
    // স্বাস্থ্য
    ['স্বাস্থ্য', '😴', 'Sleep Log', 'কাল রাতে কত ঘণ্টা ঘুম', numberLog('sleep', 'ঘণ্টা')],
    ['স্বাস্থ্য', '⏰', 'Wake-up Log', 'আজ কখন ঘুম ভাঙল', (box) => {
      const t = inp('', 'time'), o = out();
      const draw = () => { const d = get('wake', {}); o.textContent = `আজ উঠেছ: ${d[today()] || '—'}`; };
      box.append(t, btn('Save', () => { if (t.value) { const d = get('wake', {}); d[today()] = t.value; set('wake', d); draw(); } }), o); draw(); }],
    ['স্বাস্থ্য', '🏃', 'Exercise Log', 'আজ ব্যায়াম কত মিনিট', numberLog('exercise', 'মিনিট')],
    ['স্বাস্থ্য', '👣', 'Steps Log', 'আজ কত step হাঁটলে', numberLog('steps', 'step')],
    ['স্বাস্থ্য', '📖', 'Reading Tracker', 'আজ কত পৃষ্ঠা পড়লে', numberLog('reading', 'পৃষ্ঠা')],
    ['স্বাস্থ্য', '🫁', 'Breathing Exercise', '২ মিনিট শ্বাসের অনুশীলন', simpleTimer(2, 'হয়ে গেছে — মন শান্ত 🫁')],
    ['স্বাস্থ্য', '👀', '20-20-20 Eye Rule', '২০ মিনিট পর দূরে তাকাও', simpleTimer(20, 'এবার ২০ সেকেন্ড দূরে তাকাও 👀')],
    ['স্বাস্থ্য', '🧘', 'Stretch Break', '৫ মিনিট শরীর ছাড়াও', simpleTimer(5, 'Stretch শেষ 🧘')],
    ['স্বাস্থ্য', '🪑', 'Posture Check', '৩০ মিনিট পর সোজা হয়ে বসো', simpleTimer(30, 'পিঠ সোজা করো 🪑')],
    ['স্বাস্থ্য', '🤕', 'Headache Log', 'মাথাব্যথা কতটা (0–10), pattern বুঝতে', numberLog('headache', '/10')],
    // অভ্যাস / challenge
    ['অভ্যাস', '✅', 'Habit Checklist', 'নিজের অভ্যাসের তালিকা', checklist('habits', ['পড়াশোনা', 'ব্যায়াম', 'phone কম', 'সময়মতো ঘুম'])],
    ['অভ্যাস', '🚫', 'No Social Media Challenge', 'আজ social media ছাড়া দিন', challenge('no_social')],
    ['অভ্যাস', '🍽️', 'Phone-Free Meal', 'খাওয়ার সময় phone নয়', challenge('phone_free_meal')],
    ['অভ্যাস', '📴', 'Screen-Free Timer', '৩০ মিনিট screen ছাড়া', simpleTimer(30, 'Screen-free ৩০ মিনিট শেষ 📴')],
    ['অভ্যাস', '⏳', 'App Limit Timer', 'একটা app-এর জন্য নিজের সীমা বেঁধে countdown', (box) => {
      const i = inp('কত মিনিটের সীমা', 'number'), o = out(); let timer = null;
      box.append(i, btn('শুরু', () => { const mins = parseInt(i.value); if (!(mins > 0)) return;
        clearInterval(timer); let left = mins * 60;
        timer = setInterval(() => { o.textContent = `বাকি ${Math.floor(left / 60)}:${String(left % 60).padStart(2, '0')}`;
          if (left-- <= 0) { clearInterval(timer); o.textContent = 'সীমা শেষ — app বন্ধ করো ⏳';
            if (window.AndroidBridge && AndroidBridge.postNotification) AndroidBridge.postNotification('Focus Mood', 'App limit শেষ'); } }, 1000); }), o); }],
    ['অভ্যাস', '🎯', 'Daily Focus Goal', 'আজ মোট কত মিনিট focus লক্ষ্য', goalProgress('daily_goal', 'দৈনিক লক্ষ্য')],
    ['অভ্যাস', '📅', 'Weekly Focus Goal', 'সপ্তাহে মোট কত মিনিট লক্ষ্য', goalProgress('weekly_goal', 'সাপ্তাহিক লক্ষ্য')],
    // stats / reward
    ['Stats', '🏆', 'Best Day', 'সবচেয়ে বেশি focus-এর দিন', (box) => { const o = out();
      const e = Object.entries(hist()).sort((a, b) => b[1].minutes - a[1].minutes)[0];
      o.textContent = e ? `${e[0]}: ${e[1].minutes} মিনিট, ${e[1].sessions} session` : 'এখনো session নেই।'; box.append(o); }],
    ['Stats', '📊', 'Average Session', 'গড়ে এক session কত মিনিট', (box) => { const o = out();
      const v = Object.values(hist()); const mins = v.reduce((a, x) => a + x.minutes, 0), ses = v.reduce((a, x) => a + x.sessions, 0);
      o.textContent = ses ? `মোট ${ses} session, গড় ${(mins / ses).toFixed(1)} মিনিট` : 'এখনো session নেই।'; box.append(o); }],
    ['Stats', '🔢', 'Total Sessions', 'সব মিলিয়ে কয়টা session', (box) => { const o = out();
      o.textContent = `${Object.values(hist()).reduce((a, x) => a + x.sessions, 0)} session শেষ হয়েছে।`; box.append(o); }],
    ['Stats', '💯', 'Focus Score Today', 'আজকের focus score (লক্ষ্যের তুলনায়)', (box) => { const o = out();
      const goal = get('daily_goal', 120), doneMin = hist()[today()]?.minutes || 0;
      o.textContent = `Score: ${Math.min(100, Math.round(doneMin / goal * 100))}/100 (${doneMin}/${goal} মিনিট)`; box.append(o); }],
    ['Stats', '🪙', 'Reward Points', 'Session আর task থেকে point', (box) => { const o = out();
      const ses = Object.values(hist()).reduce((a, x) => a + x.sessions, 0);
      const tasks = JSON.parse(localStorage.getItem('fm_todo_tasks') || '[]').filter(t => t.completed).length;
      o.textContent = `${ses * 10 + tasks * 5} point (session ${ses}×10 + task ${tasks}×5)`; box.append(o); }],
    ['Stats', '🎖️', 'Level & Badge', 'Point অনুযায়ী level', (box) => { const o = out();
      const ses = Object.values(hist()).reduce((a, x) => a + x.sessions, 0);
      const lvl = ses >= 100 ? '🏆 Master' : ses >= 50 ? '🥇 Expert' : ses >= 20 ? '🥈 Regular' : ses >= 5 ? '🥉 Starter' : '🌱 Beginner';
      o.textContent = `${lvl} — ${ses} session শেষ`; box.append(o); }],
    ['Stats', '🧾', 'Weekly Report', 'সপ্তাহের সারাংশ, copy করে পাঠানো যায়', (box) => { const o = out();
      const week = Object.entries(hist()).filter(([k]) => (Date.now() - new Date(k)) < 7 * 86400000);
      const mins = week.reduce((a, [, v]) => a + v.minutes, 0), ses = week.reduce((a, [, v]) => a + v.sessions, 0);
      const text = `এই সপ্তাহে focus: ${mins} মিনিট, ${ses} session, ${week.length} দিন।`;
      o.textContent = text;
      box.append(o, btn('Copy করো', () => { if (navigator.clipboard) navigator.clipboard.writeText(text); })); }],
    ['Stats', '💾', 'Backup / Export', 'সব data JSON হিসেবে নামাও', (box) => { const o = out();
      box.append(btn('Export করো', () => { const data = {};
        for (let i = 0; i < localStorage.length; i++) { const k = localStorage.key(i); data[k] = localStorage.getItem(k); }
        const a = el('a'); a.href = URL.createObjectURL(new Blob([JSON.stringify(data)], { type: 'application/json' }));
        a.download = 'focusmood-backup.json'; a.click(); o.textContent = 'Backup নামানো হয়েছে।'; }), o); }],
    ['Stats', '📥', 'Import Backup', 'আগের backup ফিরিয়ে আনো', (box) => { const o = out(); const f = inp('', 'file');
      f.onchange = () => { const file = f.files[0]; if (!file) return;
        file.text().then(t => { const data = JSON.parse(t);
          Object.entries(data).forEach(([k, v]) => localStorage.setItem(k, v));
          o.textContent = 'Import হয়েছে — app আবার খোলো।'; }).catch(() => { o.textContent = 'File ঠিক নেই।'; }); };
      box.append(f, o); }],
    // মন ভালো
    ['মন ভালো', '💬', 'Quote of the Day', 'আজকের কথা', (box) => { const o = out();
      o.textContent = QUOTES[new Date().getDate() % QUOTES.length]; box.append(o); }],
    ['মন ভালো', '🌟', 'Affirmation', 'নিজেকে বলার কথা, বদলাতে tap', (box) => { const o = out(); let i = 0;
      o.textContent = AFFIRM[0];
      box.append(o, btn('আরেকটা', () => { o.textContent = AFFIRM[++i % AFFIRM.length]; })); }],
    ['মন ভালো', '✉️', 'Study Buddy Message', 'বন্ধুকে পাঠানোর তৈরি message', (box) => { const o = out();
      const text = 'আজ একসাথে ২৫ মিনিট focus করে পড়ি? Phone দূরে রেখে শুরু করি।';
      o.textContent = text;
      box.append(o, btn('Copy করো', () => { if (navigator.clipboard) navigator.clipboard.writeText(text); })); }],
    ['মন ভালো', '🎁', 'Reward Yourself', 'লক্ষ্য পূরণ হলে নিজের পুরস্কার ঠিক রাখো', listAdd('rewards', 'পুরস্কার, যেমন: প্রিয় গান শোনা', 'কী পূরণ হলে')],
  ];

  function render(filter) {
    const grid = document.getElementById('featuresGrid');
    if (!grid) return;
    grid.innerHTML = '';
    let lastCat = '';
    F.filter(f => !filter || (f[1] + f[2] + f[3] + f[0]).toLowerCase().includes(filter)).forEach(f => {
      if (f[0] !== lastCat) { lastCat = f[0]; grid.append(el('div', 'feat-cat', f[0])); }
      const card = el('div', 'feat-card');
      card.append(el('h4', null, f[1] + ' ' + f[2]), el('p', null, f[3]));
      try { f[4](card); } catch (e) { card.append(el('p', null, 'এই feature-এ সমস্যা: ' + e.message)); }
      grid.append(card);
    });
    if (!grid.children.length) grid.append(el('p', null, 'কিছু মিলল না — অন্য নামে খুঁজো।'));
  }

  document.addEventListener('DOMContentLoaded', () => {
    render('');
    const search = document.getElementById('featureSearch');
    if (search) search.addEventListener('input', () => render(search.value.trim().toLowerCase()));
    const moreTab = document.getElementById('navTabMore');
    if (moreTab) moreTab.addEventListener('click', () => {
      ['tabHomeView', 'tabHistoryView'].forEach(id => {
        const v = document.getElementById(id); if (v) { v.classList.add('hidden'); v.classList.remove('active'); } });
      ['navTabHome', 'navTabHistory'].forEach(id => {
        const t = document.getElementById(id); if (t) t.classList.remove('active'); });
      const view = document.getElementById('tabMoreView');
      if (view) { view.classList.remove('hidden'); view.classList.add('active'); }
      moreTab.classList.add('active');
      render((search && search.value.trim().toLowerCase()) || '');
      window.scrollTo({ top: 0, behavior: 'smooth' });
    });
  });
  window.__featureCount = F.length;
})();
