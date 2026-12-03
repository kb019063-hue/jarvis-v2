package com.arena.duelist;

import android.graphics.Path;

/**
 * v0.4.0 combat-feel renderer. Every scratch object is allocated once here and
 * reused, so the whole feel layer costs zero graphics objects per frame (Draw)
 * and zero bytes per frame beyond primitive locals (AllocAudit).
 *
 * Two coordinate spaces:
 *  - drawWorld() runs inside the zoomed/translated camera transform: world units.
 *  - drawHud() runs inside the HUD's scale transform: virtual view units.
 *
 * Nothing here can influence simulation. It only reads CombatFeel state.
 */
public final class FeelFx {

    private final Path scratchPath = new Path();
    private final TextBuf label = new TextBuf(96);

    // -------------------------------------------------------------- world layer

    public void drawWorld(Painter g, CombatFeel f, Fighter[] fighters, int count, float time) {
        drawMarks(g, f);
        drawStreak(g, f);
        drawTells(g, f, fighters, count, time);
        drawWarnings(g, f);
        drawGraze(g, f);
        drawKoRing(g, f);
        drawHeatAura(g, f, fighters, count, time);
        g.reset();
    }

    /** F3: temporary scorch/crack decals where heavy blows landed. */
    private void drawMarks(Painter g, CombatFeel f) {
        for (int i = 0; i < f.markT.length; i++) {
            float t = f.markT[i];
            if (t <= 0f) continue;
            int a = (int) (105f * t);
            float size = f.markSize[i] * (1.25f - t * 0.25f);
            g.oval(f.markX[i], f.markY[i], size, size * 0.34f,
                    Painter.withAlpha(f.markCol[i], a));
            g.oval(f.markX[i], f.markY[i], size * 0.45f, size * 0.16f,
                    Painter.withAlpha(0xFFFFFFFF, (int) (60f * t)));
        }
    }

    /** G12: air compression at the blade tip on a very fast swing. */
    private void drawStreak(Painter g, CombatFeel f) {
        if (f.streakA <= 0.01f) return;
        int a = (int) (170f * Math.min(1f, f.streakA));
        float len = 16f + 22f * f.streakA;
        for (int i = 0; i < 3; i++) {
            float off = (i - 1) * 4.2f;
            g.stroke(f.streakX - f.streakDy * off,
                    f.streakY + f.streakDx * off,
                    f.streakX + f.streakDx * len - f.streakDy * off,
                    f.streakY + f.streakDy * len + f.streakDx * off,
                    2.4f - i * 0.6f, Painter.withAlpha(0xFFE8F6FF, a / (i + 1)));
        }
    }

    /** E1: a short, faint family-shaped arc on a CPU wind-up. */
    private void drawTells(Painter g, CombatFeel f, Fighter[] fighters, int count, float time) {
        for (int i = 0; i < f.tellA.length; i++) {
            float a = f.tellA[i];
            if (a <= 0.02f) continue;
            int fam = f.tellFamily[i];
            int col = Painter.withAlpha(0xFFFF6B7A, (int) (150f * a));
            float cx = i < count && fighters[i] != null ? fighters[i].handX() : f.tellX[i];
            float cy = i < count && fighters[i] != null ? fighters[i].handY() : f.tellY[i] - 24f;
            float radius = (fam == CombatFeel.FAM_OVERHEAD ? 36f
                    : fam == CombatFeel.FAM_POLE ? 30f : 26f);
            // A segmented arc avoids any Canvas.drawArc() dependency and the
            // RectF it would need; all coordinates come from the same Path.
            Path p = scratchPath;
            p.reset();
            float sweep = (fam == CombatFeel.FAM_THRUST ? 0.7f : 1.5f);
            float base = (fam == CombatFeel.FAM_OVERHEAD ? -2.4f : -0.9f)
                    + (float) Math.sin(time * 9f) * 0.06f;
            for (int k = 0; k <= 6; k++) {
                float ang = base + sweep * (k / 6f);
                float x = cx + (float) Math.cos(ang) * radius;
                float y = cy + (float) Math.sin(ang) * radius;
                if (k == 0) p.moveTo(x, y); else p.lineTo(x, y);
            }
            g.line.setColor(col);
            g.line.setStrokeWidth(3.4f);
            g.c.drawPath(p, g.line);
            g.circle(cx, cy, 3.2f + 2f * a, Painter.withAlpha(0xFFFFD166, (int) (120f * a)));
        }
    }

    /** E2: a thin tracer along the path of an incoming shot. */
    private void drawWarnings(Painter g, CombatFeel f) {
        for (int i = 0; i < f.warnT.length; i++) {
            float t = f.warnT[i];
            if (t <= 0.01f) continue;
            float dx = f.warnDx[i], dy = f.warnDy[i];
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1f) continue;
            float ux = dx / len, uy = dy / len;
            float reach = Math.min(190f, len * 0.30f);
            int a = (int) (110f * t);
            g.stroke(f.warnX[i], f.warnY[i],
                    f.warnX[i] + ux * reach, f.warnY[i] + uy * reach,
                    1.6f, Painter.withAlpha(0xFFFF6B6B, a));
            g.circle(f.warnX[i], f.warnY[i], 3.6f,
                    Painter.withAlpha(0xFFFFDDDD, (int) (150f * t)));
        }
    }

    /** F2: near-miss graze spark. */
    private void drawGraze(Painter g, CombatFeel f) {
        if (f.grazeT <= 0.01f) return;
        float u = f.grazeT / 0.32f;
        int a = (int) (210f * u);
        g.circle(f.grazeX, f.grazeY, 2.5f + 7f * (1f - u),
                Painter.withAlpha(0xFF8FF0FF, a / 3));
        g.stroke(f.grazeX - 9f, f.grazeY - 5f, f.grazeX + 9f, f.grazeY + 5f,
                1.6f, Painter.withAlpha(0xFFFFFFFF, a));
        g.stroke(f.grazeX - 8f, f.grazeY + 6f, f.grazeX + 8f, f.grazeY - 6f,
                1.4f, Painter.withAlpha(0xFF8FF0FF, a));
    }

    /** C2/C5/F1: shockwave plus a weapon-family flourish at the K.O. point. */
    private void drawKoRing(Painter g, CombatFeel f) {
        if (f.koRingT <= 0.01f) return;
        float u = 1f - f.koRingT;
        float radius = (12f + u * (f.rareFinish ? 92f : 62f)) * f.koLaunch;
        int a = (int) (190f * f.koRingT);
        int col = f.rareFinish ? 0xFFFFD166 : 0xFFF2F6FF;
        g.line.setColor(Painter.withAlpha(col, a));
        g.line.setStrokeWidth(f.rareFinish ? 6f : 4f);
        g.c.drawCircle(f.koRingX, f.koRingY, radius, g.line);
        g.line.setColor(Painter.withAlpha(0xFFFFFFFF, a / 2));
        g.line.setStrokeWidth(1.8f);
        g.c.drawCircle(f.koRingX, f.koRingY, radius * 0.74f, g.line);
        // Directional debris along the real killing-blow vector (C2).
        for (int i = 1; i <= 5; i++) {
            float d = radius * (0.28f + i * 0.11f);
            float spread = (i - 3) * 0.22f;
            float vx = f.koDirX * (float) Math.cos(spread) - f.koDirY * (float) Math.sin(spread);
            float vy = f.koDirX * (float) Math.sin(spread) + f.koDirY * (float) Math.cos(spread);
            g.circle(f.koRingX + vx * d, f.koRingY + vy * d, 2.6f,
                    Painter.withAlpha(col, (int) (a * (1f - i * 0.14f))));
        }
        switch (f.koFlourish) {
            case 1: // ranged: smoke ring
                for (int i = 0; i < 6; i++) {
                    float ang = i * 1.0472f + u;
                    g.circle(f.koRingX + (float) Math.cos(ang) * (18f + u * 26f),
                            f.koRingY + (float) Math.sin(ang) * (12f + u * 16f),
                            4f + u * 5f, Painter.withAlpha(0xFFCBD5E1, (int) (80f * f.koRingT)));
                }
                break;
            case 2: // overhead / flex: ground decal
                g.oval(f.koRingX, f.koRingY + 22f, 34f + u * 30f, 7f + u * 4f,
                        Painter.withAlpha(0xFF94A3B8, (int) (120f * f.koRingT)));
                break;
            case 3: // cut / draw: fading plasma scorch
                g.stroke(f.koRingX - radius * 0.7f, f.koRingY + 10f,
                        f.koRingX + radius * 0.7f, f.koRingY - 10f,
                        3.2f, Painter.withAlpha(0xFF7DF9FF, (int) (150f * f.koRingT)));
                break;
            default:
                break;
        }
    }

    /** D2: at high heat the player's fighter picks up a subtle aura. */
    private void drawHeatAura(Painter g, CombatFeel f, Fighter[] fighters, int count, float time) {
        if (f.heat < 35f || count <= 0 || fighters[0] == null || fighters[0].dead) return;
        float u = (f.heat - 35f) / 65f;
        Fighter p = fighters[0];
        float pulse = 0.82f + 0.18f * (float) Math.sin(time * 8f);
        int a = (int) (70f * u * pulse);
        g.circle(p.x, p.y - 6f, 30f + u * 9f, Painter.withAlpha(0xFFFF8A3D, a / 3));
        g.line.setColor(Painter.withAlpha(0xFFFFB347, a));
        g.line.setStrokeWidth(1.8f + u * 1.6f);
        g.c.drawCircle(p.x, p.y - 6f, 27f + u * 8f, g.line);
        if (f.heatPulse > 0f) {
            g.circle(p.x, p.y - 6f, 34f + (1f - f.heatPulse) * 18f,
                    Painter.withAlpha(0xFFFFD166, (int) (60f * f.heatPulse)));
        }
    }

    // ---------------------------------------------------------------- HUD layer

    /**
     * Screen-space overlay. reward flight, combo, heat, callout, vignette and
     * the graded white impact flash all live here.
     */
    public void drawHud(Painter g, CombatFeel f, float viewW, float viewH,
                        float camX, float camY, float zoom, int combo, float time,
                        int coins, int xp, boolean lean) {
        drawVignette(g, f, viewW, viewH, time);
        drawRewardFlight(g, f, camX, camY, zoom, coins, xp);
        drawHeatBar(g, f, viewW);
        drawCombo(g, f, viewW, combo);
        drawCallout(g, f, viewW, viewH);
        drawRivalry(g, f, viewW);
        drawFlash(g, f, viewW, viewH, camX, camY, zoom, lean);
        g.reset();
    }

    /** F5: low-health last-stand vignette; cosmetic, no comeback damage. */
    private void drawVignette(Painter g, CombatFeel f, float viewW, float viewH, float time) {
        if (f.lastStand <= 0.01f) return;
        float pulse = 0.6f + 0.4f * (float) Math.sin(time * 5.5f);
        int a = (int) (105f * f.lastStand * pulse);
        int col = Painter.withAlpha(0xFFFF3B52, a);
        g.rect(0, 78, viewW, 22, col);
        g.rect(0, viewH - 22, viewW, 22, col);
        float sideH = Math.max(0f, viewH - 122f);
        g.rect(0, 100, 22, sideH, col);
        g.rect(viewW - 22, 100, 22, sideH, col);
    }

    /** C4: coins / XP visibly travel from the K.O. into the HUD counter. */
    private void drawRewardFlight(Painter g, CombatFeel f, float camX, float camY, float zoom,
                                  int coins, int xp) {
        if (f.rewardT <= 0.01f) return;
        float t = 1f - f.rewardT;
        float sx = (f.rewardX - camX) * zoom;
        float sy = (f.rewardY - camY) * zoom;
        float ex = 32f, ey = 146f;
        label.clear().append("COINS ").append(coins).append("   XP ").append(xp);
        g.size(10f);
        g.text(label, 20f, 143f, 0xFFFFD166);
        for (int i = 0; i < 3; i++) {
            float k = Math.max(0f, Math.min(1f, t - i * 0.07f));
            float x = sx + (ex - sx) * k;
            float y = sy + (ey - sy) * k - (float) Math.sin(k * 3.14159f) * 26f;
            int a = (int) (230f * (1f - k * 0.35f) * Math.min(1f, f.rewardT * 2.5f));
            g.circle(x, y, 4.2f - i * 0.5f, Painter.withAlpha(0xFFFFD166, a));
            g.circle(x, y, 1.9f, Painter.withAlpha(0xFFFFFFFF, a));
        }
    }

    /** D1: a compact heat gauge under the top HUD strip. */
    private void drawHeatBar(Painter g, CombatFeel f, float viewW) {
        float w = 128f, x = (viewW - w) * 0.5f, y = 68f;
        g.rrect(x, y, w, 5f, 2.5f, 0x44000000);
        float pct = Math.max(0f, Math.min(1f, f.heat / 100f));
        if (pct > 0.005f) {
            int col = f.heat >= 70f ? 0xFFFF6B35 : (f.heat >= 35f ? 0xFFFFB347 : 0xFF7DD3FC);
            g.rrect(x, y, w * pct, 5f, 2.5f,
                    Painter.withAlpha(col, 200 + (int) (55f * f.heatPulse)));
        }
        if (f.heatPulse > 0.02f) {
            g.circle(x + w * pct, y + 2.5f, 3f + 4f * f.heatPulse,
                    Painter.withAlpha(0xFFFFFFFF, (int) (140f * f.heatPulse)));
        }
    }

    /** D3: combo readout grows with the streak and jars on the break. */
    private void drawCombo(Painter g, CombatFeel f, float viewW, int combo) {
        // Only show the combo banner once the streak is meaningful; short
        // 2-3 hit trades don't warrant a center-screen readout.
        boolean broken = combo < 2 && f.comboBreak > 0f;
        int shown = broken ? f.comboPeak : combo;
        int threshold = 4;
        if (shown < threshold) return;
        float size = Math.min(30f, 14f + shown * 1.4f);
        float jitter = broken ? (f.comboBreak / 0.45f) * 3.5f : 0f;
        label.clear().append(shown).append(" HIT COMBO");
        g.size(size);
        g.textShadowCenter(label, viewW * 0.5f + jitter, 126f,
                broken ? 0xFFFF6B7A : 0xFFFFD166, 2f);
        if (broken) {
            g.size(11f);
            g.textCenter("COMBO BROKEN", viewW * 0.5f, 144f,
                    Painter.withAlpha(0xFFFF8FA0, (int) (200f * f.comboBreak / 0.45f)));
        }
    }

    /** C3/C5: one contextual, skippable line assembled from the actual K.O. */
    private void drawCallout(Painter g, CombatFeel f, float viewW, float viewH) {
        float life = Math.max(f.calloutT, f.rareFinish ? f.koRingT : 0f);
        if (life <= 0.01f || f.callout.length() == 0) return;
        int a = (int) (255f * Math.min(1f, life * 3f));
        g.size(f.rareFinish ? 24f : 19f);
        g.textShadowCenter(f.callout, viewW * 0.5f, viewH * 0.30f,
                Painter.withAlpha(f.rareFinish ? 0xFFFFD166 : 0xFFF2F6FF, a), 3f);
        if (f.rareFinish && f.koRingT > 0.01f) {
            g.size(11f);
            g.textCenter("SPECIAL FINISH", viewW * 0.5f, viewH * 0.30f + 20f,
                    Painter.withAlpha(0xFFFFB347, (int) (220f * f.koRingT)));
        }
    }

    /** D4: head-to-head record against the rival weapon / difficulty. */
    private void drawRivalry(Painter g, CombatFeel f, float viewW) {
        if (f.rivalKey < 0 || f.rivalLosses < 2 || f.rivalLosses <= f.rivalWins) return;
        label.clear().append("RIVAL  ").append(f.rivalWins).append(" - ")
                .append(f.rivalLosses);
        g.size(11f);
        g.text(label, 20f, 126f, 0xCCFFB3B3);
    }

    /** B2: graded impact / K.O. flash, scaled down by Reduce Effects. */
    private void drawFlash(Painter g, CombatFeel f, float viewW, float viewH,
                           float camX, float camY, float zoom, boolean lean) {
        int a = (int) (90f * f.flash + 80f * f.koFlash);
        if (a <= 1) return;
        if (!lean) {
            g.rect(0, 0, viewW, viewH, Painter.withAlpha(0xFFFFFFFF, Math.min(120, a)));
            return;
        }
        // On slow devices, avoid blending a translucent rectangle over every
        // screen pixel after every hit. A local bloom still marks the contact.
        boolean ko = f.koFlash > f.flash;
        float x = ((ko ? f.koRingX : f.sparkX) - camX) * zoom;
        float y = ((ko ? f.koRingY : f.sparkY) - camY) * zoom;
        float radius = 44f + 8f * f.hitTier;
        g.circle(x, y, radius, Painter.withAlpha(0xFFFFFFFF, Math.min(80, a)));
    }
}
