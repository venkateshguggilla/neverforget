"""Writes the Play Store icon and feature-graphic pages for both apps; render.sh turns them into PNGs."""
import os

OUT = os.path.dirname(os.path.abspath(__file__))

BELL = ("M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,16v-5c0,-3.07 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 "
        "-1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z")
SPARKLE = ("M10,2l1.9,5.1L17,9l-5.1,1.9L10,16l-1.9,-5.1L3,9l5.1,-1.9zM18,13l0.95,2.55L21.5,16.5l-2.55,0.95L18,20"
           "l-0.95,-2.55L14.5,16.5l2.55,-0.95zM18,2l0.7,1.8L20.5,4.5l-1.8,0.7L18,7l-0.7,-1.8L15.5,4.5l1.8,-0.7z")

APPS = {
    "neverforget": dict(start="#0D6EFD", end="#0A58CA", ring="#0B5ED7", name="NeverForget",
                        tagline="Reminders and alarms you won’t miss",
                        chips=["In 15 min or at 12:30", "Mon · Wed · Fri", "Every 5th", "Real alarms", "Voice"]),
    "neverforget-ai": dict(start="#6F42C1", end="#59359A", ring="#643BB0", name="NeverForget AI",
                           tagline="Say it your way. On-device AI understands.",
                           chips=["“ping me after lunch”", "Private, on-device", "Weekly · Monthly · Yearly", "Real alarms"]),
}


def icon_svg(a, size, rounded=False):
    """The launcher icon as one square: gradient background, white bell, amber check badge.
    viewBox 18..90 is the part of the 108-unit adaptive icon a launcher shows."""
    rx = ' rx="16"' if rounded else ""
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="18 18 72 72">
  <defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="{a['start']}"/><stop offset="1" stop-color="{a['end']}"/></linearGradient></defs>
  <rect x="18" y="18" width="72" height="72" fill="url(#g)"{rx}/>
  <g transform="translate(30 28) scale(2)"><path fill="#FFFFFF" d="{BELL}"/></g>
  <circle cx="68" cy="68" r="12.5" fill="{a['ring']}"/>
  <circle cx="68" cy="68" r="10" fill="#FFC107"/>
  <path d="M63.2,68.2l3.3,3.3l6.4,-6.6" fill="none" stroke="#052C65" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"/>
</svg>'''


def page(body, w, h, bg="transparent"):
    return f'''<!doctype html><html><head><meta charset="utf-8"><style>
  html,body{{margin:0;width:{w}px;height:{h}px;overflow:hidden;background:{bg}}}
  body{{font-family:"Segoe UI Variable Display","Segoe UI",system-ui,sans-serif}}
</style></head><body>{body}</body></html>'''


def feature(key, a):
    sparkles = ""
    if key == "neverforget-ai":
        # A few soft sparkles in the corner: the "AI" app's mark.
        sparkles = f'''<svg style="position:absolute;right:46px;top:34px;opacity:.22" width="150" height="150" viewBox="0 0 24 24">
          <path fill="#fff" d="{SPARKLE}"/></svg>'''
    chips = "".join(f'<span class="chip">{c}</span>' for c in a["chips"])
    body = f'''
<div class="fg">
  <div class="glow"></div>{sparkles}
  <div class="icon">{icon_svg(a, 240, rounded=True)}</div>
  <div class="text">
    <div class="name">{a['name']}</div>
    <div class="tag">{a['tagline']}</div>
    <div class="chips">{chips}</div>
  </div>
</div>
<style>
  .fg{{position:relative;width:1024px;height:500px;overflow:hidden;
      background:linear-gradient(135deg,{a['start']} 0%,{a['end']} 100%);display:flex;align-items:center;gap:52px;padding:0 64px;box-sizing:border-box}}
  .glow{{position:absolute;width:620px;height:620px;left:-170px;top:-60px;border-radius:50%;
        background:radial-gradient(circle,rgba(255,255,255,.16),rgba(255,255,255,0) 65%)}}
  .icon{{position:relative;flex:none;filter:drop-shadow(0 18px 30px rgba(0,0,0,.28))}}
  .icon svg{{display:block;border-radius:56px;overflow:hidden}}
  .text{{position:relative;color:#fff;min-width:0}}
  .name{{font-size:68px;font-weight:700;letter-spacing:-1px;line-height:1.05}}
  .tag{{font-size:30px;line-height:1.25;margin-top:14px;opacity:.95;max-width:600px}}
  .chips{{display:flex;flex-wrap:wrap;gap:10px;margin-top:28px;max-width:620px}}
  .chip{{font-size:20px;font-weight:600;padding:8px 16px;border-radius:999px;background:rgba(255,255,255,.18);
        border:1px solid rgba(255,255,255,.35)}}
</style>'''
    return page(body, 1024, 500)


for key, a in APPS.items():
    with open(os.path.join(OUT, f"{key}-icon-512.html"), "w", encoding="utf-8") as f:
        f.write(page(icon_svg(a, 512).replace("<svg ", '<svg style="display:block" '), 512, 512))
    with open(os.path.join(OUT, f"{key}-feature-1024x500.html"), "w", encoding="utf-8") as f:
        f.write(feature(key, a))
print("ok")
