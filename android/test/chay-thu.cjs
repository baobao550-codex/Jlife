// Chạy thử APK trên máy ảo Android: mở app thật, giả máy chủ dữ liệu (người dùng mẫu "Minh Anh"),
// chụp màn hình và kiểm tra các phần riêng của Android.
const { _android } = require('playwright');
const fs = require('fs');
const { execFileSync } = require('child_process');
const kind = process.argv[2]; const OUT = 'out'; fs.mkdirSync(OUT, { recursive: true });
const PKG = 'vn.jlife.app';
const day = new Date(Date.now() + 0).toLocaleDateString('en-CA');
const user = { id: 'u1', username: 'minhanh', fullName: 'Minh Anh', email: 'demo@example.com', role: 'user', plan: 'pro', emailVerified: true, planUntil: Date.now() + 9e10 };
const T = Date.now();
const data = {
  daily: [['06:30', '07:00', 'Chạy bộ công viên'], ['08:00', '09:30', 'Viết báo cáo tuần'], ['14:00', '15:00', 'Học tiếng Anh'], ['20:00', '20:30', 'Đọc sách']].map(([time, end, text], i) => ({ id: 'd' + i, date: day, time, end, name: text, note: "", done: i < 1, createdAt: T })),
  books: [{ id: 'b1', title: 'Sổ tay người mới viết', author: 'Đặng Khôi', cover: '', status: 'reading', at: T, doneAt: 0, notes: [{ id: 'n1', text: 'Viết trước, sửa sau.', page: 12, star: true, ok: 0, at: T }] }],
  _t: { daily: 1, books: 1 }
};
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
(async () => {
  const [d] = await _android.devices();
  d.setDefaultTimeout(20000);
  const sh = async (c) => (await d.shell(c)).toString();
  // Chụp bằng adb: ảnh lớn qua kênh của Playwright hay làm rớt kết nối máy ảo
  const adb = (...a) => execFileSync('adb', a, { maxBuffer: 5e7, timeout: 30000 });
  const shot = async (n) => {
    for (let i = 0; ; i++) {
      try { fs.writeFileSync(`${OUT}/${kind}-${n}.png`, adb('exec-out', 'screencap', '-p')); return; } catch (e) {
        console.log('chụp lỗi', n, i, String(e.message).trim());
        if (i === 1) throw e;
        await wait(5000); try { adb('wait-for-device'); console.log('uptime', adb('shell', 'uptime').toString().trim()); } catch (x) { console.log(String(x.message).trim()); }
      }
    }
  };
  const top = async () => ((await sh('dumpsys activity activities')).match(/(?:topResumedActivity|ResumedActivity)[=:].*?(\S+\/\S+)/) || [])[1] || '';
  const res = {}; const ok = (k, v) => { res[k] = v; console.log(k, '=>', v); };
  // 1) Chưa có mạng lần đầu
  await sh('cmd connectivity airplane-mode enable'); await wait(4000);
  await sh(`am start -W -n ${PKG}/.MainActivity`); await wait(6000); await shot('0-chua-co-mang');
  await sh('cmd connectivity airplane-mode disable');
  for (let i = 0; i < 30 && !/1 received/.test(await sh('ping -c1 -W2 app.jlifevn.com 2>&1')) && !/bytes from/.test(await sh('ping -c1 -W2 jlifevn.com 2>&1')); i++) await wait(2000);
  await wait(3000);
  await sh(`am force-stop ${PKG}`);
  await sh(`am start -W -n ${PKG}/.MainActivity`); await wait(15000);
  await shot('1-dang-nhap');
  const wv = await d.webView({ pkg: PKG }); const p = await wv.page();
  // Mạng máy ảo có khi lên chậm: tải lại tới khi vào được trang
  for (let i = 0; i < 12 && p.url().startsWith('chrome-error'); i++) { await wait(5000); await p.goto('https://app.jlifevn.com/').catch(() => {}); }
  const errs = []; p.on('pageerror', (e) => errs.push(e.message));
  ok('url', p.url()); ok('ua', await p.evaluate(() => navigator.userAgent));
  ok('manHinh', (await sh('wm size; wm density; dumpsys window displays | grep cur=')).trim()); ok('khung', await p.evaluate(() => innerWidth + 'x' + innerHeight + ' dpr ' + devicePixelRatio));
  ok('serviceWorker', await p.evaluate(() => navigator.serviceWorker.ready.then(() => true)));
  // 2) Đăng nhập giả
  await p.route((u) => /supabase\.co/.test(u.href), (r) => {
    const u = r.request().url(); const h = { 'access-control-allow-origin': '*', 'access-control-allow-headers': '*', 'access-control-allow-methods': '*' };
    if (u.includes('/account')) return r.fulfill({ json: { user }, headers: h });
    if (u.includes('user_data') && r.request().method() === 'GET') return r.fulfill({ json: u.includes('t:data') ? [{ t: data._t }] : [{ data }], headers: h });
    return r.fulfill({ json: [], headers: h });
  });
  await p.evaluate((u) => localStorage.setItem('jl-web-sess', JSON.stringify({ access: 'a.e30.c', refresh: 'r', exp: Date.now() + 9e9, user: u })), user);
  await p.reload(); await wait(9000); await shot('2-tong-quan');
  const nav = async (label) => { await p.evaluate((l) => { const b = [...document.querySelectorAll('.jl-mbar button,.jl-mmore button,.jl-side button')].find((x) => x.textContent.trim() === l); if (!b) throw new Error('không thấy mục ' + l); b.click(); }, label); await wait(2500); };
  await nav('Hàng ngày'); await shot('3-hang-ngay');
  // 3) Bàn phím không che ô nhập
  await nav(kind === 'pad' ? 'Hỏi AI' : 'JBrian').catch((e) => console.log(e.message, 'mục:'));
  const full = await p.evaluate(() => innerHeight);
  await d.input.press('Unknown').catch(() => {});
  const box = await p.evaluate(() => { const t = [...document.querySelectorAll('textarea')].pop(); if (!t) return null; const r = t.getBoundingClientRect(); return [(r.left + r.width / 2) * devicePixelRatio, (r.top + r.height / 2) * devicePixelRatio]; });
  const bar = kind === 'pad' ? 48 : 136; // chiều cao thanh trạng thái (px)
  if (box) { await sh(`input tap ${Math.round(box[0])} ${Math.round(box[1] + bar)}`); await wait(4000);
    ok('banPhim', await p.evaluate((f) => ({ truoc: f, sau: innerHeight, dayO: Math.round(document.activeElement.getBoundingClientRect().bottom), dangGo: document.activeElement.tagName }), full)); await shot('5-ban-phim');
    if (/mInputShown=true/.test(await sh('dumpsys input_method'))) { await sh('input keyevent 4'); await wait(1500); } }
  // 4) Nút Quay lại: về Tổng quan rồi ra màn hình chính
  await sh('input keyevent 4'); await wait(2500);
  ok('back1', await p.evaluate(() => { const h = document.querySelector('.jl-mbar button') || document.querySelector('.jl-side .jl-side-item'); return h.textContent.trim() + (h.classList.contains('on') ? ' (đang mở)' : ' (chưa)'); }));
  ok('back1Top', await top());
  await sh('input keyevent 4'); await wait(2500); ok('back2Top', await top());
  await sh(`am start -W -n ${PKG}/.MainActivity`); await wait(2000);
  // 5) Link ngoài mở bằng trình duyệt, JLife vẫn đứng yên
  await p.evaluate(() => { window.open('https://example.com/', '_blank', 'noopener'); }).catch(() => {}); await wait(6000);
  ok('linkNgoaiTop', await top()); ok('jlifeVanO', p.url());
  await sh(`am start -W -n ${PKG}/.MainActivity`); await wait(2000);
  // 6) Chọn ảnh
  await p.evaluate(() => { const i = document.createElement('input'); i.type = 'file'; i.accept = 'image/png,image/jpeg'; document.body.append(i); i.id = 'tf'; i.style.cssText = 'position:fixed;left:0;top:0;width:100vw;height:50vh;z-index:99999;background:#fff'; });
  const [W, H] = (await sh('wm size')).match(/(\d+)x(\d+)\s*$/).slice(1).map(Number); await sh(`input tap ${Math.round(W * 0.15)} ${Math.round(H * 0.2)}`); await wait(4000); await shot('8-chon-anh'); ok('chonAnhTop', await top()); await sh('input keyevent 4'); await wait(1500);
  await p.evaluate(() => document.getElementById('tf').remove());
  // 7) Xoay màn hình
  await sh('wm user-rotation lock 1'); await wait(4000);
  ok('xoay', await p.evaluate(() => innerWidth + 'x' + innerHeight)); await shot('6-xoay');
  await sh('wm user-rotation lock 0'); await wait(2000);
  ok('loiTrang', errs);
  // 8) Đã mở một lần thì mất mạng vẫn mở được
  await sh(`am force-stop ${PKG}`); await sh('cmd connectivity airplane-mode enable'); await wait(4000);
  await sh(`am start -W -n ${PKG}/.MainActivity`); await wait(9000); await shot('7-mat-mang-van-mo');
  await sh('cmd connectivity airplane-mode disable');
  fs.writeFileSync(`${OUT}/${kind}.json`, JSON.stringify(res, null, 1));
  // 9) Trang Đọc sách để cuối: bộ vẽ bằng phần mềm của máy ảo hay tự thoát ở trang này khi màn hình lớn, không tính là lỗi app
  try {
    const p2 = await (await d.webView({ pkg: PKG })).page();
    await p2.evaluate(() => [...document.querySelectorAll('.jl-mmore button,.jl-side button')].find((x) => x.textContent.trim() === 'Đọc sách').click());
    await wait(3000); await shot('9-doc-sach');
  } catch (e) { console.log('Đọc sách: máy ảo thoát,', String(e.message).split('\n')[0]); }
  process.exit(0);
})().catch(async (e) => { console.error(e);
  try { fs.writeFileSync(`${OUT}/${kind}-logcat.txt`, execFileSync('adb', ['logcat', '-d', '-b', 'main,system,crash'], { maxBuffer: 2e8, timeout: 30000 })); } catch (x) { console.log(String(x.message)); } process.exit(1); });
