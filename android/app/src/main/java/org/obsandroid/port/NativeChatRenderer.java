// SPDX-License-Identifier: GPL-2.0-or-later
package org.obsandroid.port;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.ImageSpan;
import android.text.style.StyleSpan;
import android.util.LruCache;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure native Android Canvas renderer for OBS Live Chat source.
 * Draws all 10 modern streamer designs directly into an ARGB_8888 Bitmap pushed to OBS textures,
 * with automatic word wrapping, proportional avatars/emojis/badges, smooth slide-in animation,
 * and true 0% background opacity (zero residual border or shadow).
 */
final class NativeChatRenderer {

    static final class Segment {
        final String text;
        final String emoteUrl;

        private Segment(String text, String emoteUrl) {
            this.text = text;
            this.emoteUrl = emoteUrl;
        }

        static Segment text(String t) {
            return new Segment(t != null ? t : "", null);
        }

        static Segment emote(String url, String fallback) {
            return new Segment(fallback != null ? fallback : "", url);
        }
    }

    static final class ChatMessage {
        final String id;
        final String author;
        final int authorColor;
        final String badge;
        final String avatarUrl;
        final List<Segment> segments;
        final long arrivedAtMs;
        final boolean isSystemStatus;
        final String platform;
        final String channel;
        final String channelKey;

        ChatMessage(String id, String author, int authorColor, String badge,
                    String avatarUrl, List<Segment> segments, long arrivedAtMs, boolean isSystemStatus) {
            this(id, author, authorColor, badge, avatarUrl, segments, arrivedAtMs, isSystemStatus, "", "", "");
        }

        ChatMessage(String id, String author, int authorColor, String badge,
                    String avatarUrl, List<Segment> segments, long arrivedAtMs, boolean isSystemStatus,
                    String platform, String channel, String channelKey) {
            this.id = id;
            this.author = author != null ? author : "";
            this.authorColor = authorColor;
            this.badge = badge != null ? badge : "";
            this.avatarUrl = avatarUrl != null ? avatarUrl : "";
            this.segments = segments != null ? segments : new ArrayList<>();
            this.arrivedAtMs = arrivedAtMs;
            this.isSystemStatus = isSystemStatus;
            this.platform = platform;
            this.channel = channel;
            this.channelKey = channelKey;
        }
    }

    static final class Config {
        int style = 0;       // 0..9
        int fontPx = 18;     // 12..72
        int bgOpacity = 70;  // 0..100
        int accentColor = Color.rgb(56, 189, 248);
        int width = 460;
        int height = 720;
        int renderScale = 2;
        boolean showPlatform;
        boolean showChannel;
    }

    /** Keep OBS source coordinates unchanged while rasterizing at higher density. */
    static int[] frameSize(Config cfg) {
        int width = Math.max(120, Math.min(1920, cfg.width));
        int height = Math.max(120, Math.min(1920, cfg.height));
        double scale = Math.min(Math.max(1, Math.min(3, cfg.renderScale)),
            Math.min(4096.0 / Math.max(width, height), Math.sqrt(8294400.0 / ((double) width * height))));
        return new int[] { (int) (width * scale), (int) (height * scale) };
    }

    int renderedEmotes, animatedEmotes;
    private long renderTimeMs;
    private float rasterScale = 1;

    private final class EmoteDrawable extends Drawable {
        final NativeChatImages.Image image;
        EmoteDrawable(NativeChatImages.Image image) { this.image = image; }
        @Override public void draw(Canvas canvas) {
            image.draw(canvas, getBounds(), renderTimeMs);
            renderedEmotes++;
            if (image.animated()) animatedEmotes++;
        }
        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(android.graphics.ColorFilter filter) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    static void trimCache(boolean critical) { NativeChatImages.trim(critical); }

    static Bitmap getImageOrFetch(String url, boolean circular, Runnable ready) {
        NativeChatImages.Image image = NativeChatImages.get(url, circular, ready);
        return image != null ? image.bitmap : null;
    }

    static Bitmap downscaleIfNeeded(Bitmap src, int maxDim) {
        int w = src.getWidth(), h = src.getHeight();
        if (w <= maxDim && h <= maxDim) return src;
        float scale = Math.min((float) maxDim / w, (float) maxDim / h);
        return Bitmap.createScaledBitmap(src, Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), true);
    }

    static Bitmap makeCircularAvatar(Bitmap src, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        BitmapShader shader = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float scale = Math.max((float) size / src.getWidth(), (float) size / src.getHeight());
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate((size - src.getWidth() * scale) * 0.5f, (size - src.getHeight() * scale) * 0.5f);
        shader.setLocalMatrix(m);
        p.setShader(shader);
        float r = size * 0.5f;
        c.drawCircle(r, r, r, p);
        return out;
    }

    /** Vertically centered inline emote ImageSpan that scales cleanly with fontPx. */
    private static final class CenteredEmoteSpan extends ImageSpan {
        CenteredEmoteSpan(Drawable d) {
            super(d, ALIGN_BOTTOM);
        }

        @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            if (fm != null) {
                Paint.FontMetricsInt original = paint.getFontMetricsInt();
                int center = (original.ascent + original.descent) / 2;
                fm.ascent = Math.min(original.ascent, center - getDrawable().getBounds().height() / 2);
                fm.descent = Math.max(original.descent, fm.ascent + getDrawable().getBounds().height());
                fm.top = fm.ascent; fm.bottom = fm.descent;
            }
            return getDrawable().getBounds().width();
        }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end,
                         float x, int top, int y, int bottom, Paint paint) {
            Drawable b = getDrawable();
            canvas.save();
            Paint.FontMetricsInt fm = paint.getFontMetricsInt();
            int textCenterY = y + (fm.ascent + fm.descent) / 2;
            int transY = textCenterY - b.getBounds().height() / 2;
            canvas.translate(x, transY);
            b.draw(canvas);
            canvas.restore();
        }
    }

    private static final int[] PALETTE = {
        Color.rgb(56, 189, 248),
        Color.rgb(168, 85, 247),
        Color.rgb(34, 197, 94),
        Color.rgb(236, 72, 153),
        Color.rgb(245, 158, 11),
        Color.rgb(244, 63, 94),
        Color.rgb(45, 212, 191),
        Color.rgb(129, 140, 248)
    };

    static int colorForName(String name) {
        if (name == null || name.isEmpty()) return PALETTE[0];
        return PALETTE[Math.abs(name.hashCode()) % PALETTE.length];
    }

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBadgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mAvatarPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint mTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    private final TextPaint mAuthorPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    private final TextPaint mBadgeTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    private final RectF mRect = new RectF();
    private final Path mPath = new Path();
    private boolean showPlatform, showChannel;
    private static final LruCache<String, Bitmap> PLATFORM_ICONS = new LruCache<>(24);

    private String displayAuthor(ChatMessage message) {
        return message.author + (showChannel && !message.channel.isEmpty() ? " · " + message.channel : "");
    }

    private boolean hasPlatform(ChatMessage message) { return showPlatform && !message.platform.isEmpty(); }

    private static synchronized Bitmap platformIcon(String platform, int size) {
        String key = platform + ":" + size;
        Bitmap bitmap = PLATFORM_ICONS.get(key);
        if (bitmap != null) return bitmap;
        bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor("youtube".equals(platform) ? 0xFFFF0033 : "twitch".equals(platform) ? 0xFF9146FF
            : "kick".equals(platform) ? 0xFF53FC18 : 0xFF64748B);
        canvas.drawRoundRect(0, 0, size, size, size * 0.2f, size * 0.2f, paint);
        paint.setColor("kick".equals(platform) ? Color.BLACK : Color.WHITE);
        if ("youtube".equals(platform)) {
            Path triangle = new Path(); triangle.moveTo(size * 0.38f, size * 0.26f);
            triangle.lineTo(size * 0.74f, size * 0.50f); triangle.lineTo(size * 0.38f, size * 0.74f); triangle.close();
            canvas.drawPath(triangle, paint);
        } else if ("twitch".equals(platform)) {
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(Math.max(1, size * 0.09f));
            canvas.drawRect(size * 0.24f, size * 0.18f, size * 0.77f, size * 0.67f, paint);
            canvas.drawLine(size * 0.38f, size * 0.67f, size * 0.3f, size * 0.82f, paint);
            canvas.drawLine(size * 0.44f, size * 0.31f, size * 0.44f, size * 0.51f, paint);
            canvas.drawLine(size * 0.61f, size * 0.31f, size * 0.61f, size * 0.51f, paint);
        } else {
            paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            paint.setTextSize(size * 0.77f); paint.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics metrics = paint.getFontMetrics();
            canvas.drawText("kick".equals(platform) ? "K" : "C", size * 0.5f,
                size * 0.5f - (metrics.ascent + metrics.descent) * 0.5f, paint);
        }
        PLATFORM_ICONS.put(key, bitmap);
        return bitmap;
    }

    private float drawPlatform(Canvas canvas, ChatMessage message, float x, float y, float size) {
        if (!hasPlatform(message)) return 0;
        canvas.drawBitmap(platformIcon(message.platform, Math.max(12, Math.round(size * rasterScale))),
            null, new RectF(x, y, x + size, y + size), mAvatarPaint);
        return size + 5;
    }

    /**
     * Renders the chat list into target bitmap.
     * @return true if any message is still in its entrance animation (caller should schedule another frame).
     */
    boolean render(Bitmap target, List<ChatMessage> messages, Config cfg, long nowMs, Runnable onImageReady) {
        showPlatform = cfg.showPlatform;
        showChannel = cfg.showChannel;
        renderedEmotes = animatedEmotes = 0;
        renderTimeMs = nowMs;
        Canvas canvas = new Canvas(target);
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);

        final int W = cfg.width;
        final int H = cfg.height;
        rasterScale = Math.max((float) target.getWidth() / W, (float) target.getHeight() / H);
        canvas.scale((float) target.getWidth() / W, (float) target.getHeight() / H);
        if (W <= 0 || H <= 0) return false;

        final int style = Math.max(0, Math.min(9, cfg.style));
        final float fontPx = Math.max(12, Math.min(72, cfg.fontPx));
        final float op = Math.max(0, Math.min(100, cfg.bgOpacity)) / 100f;
        final boolean zeroBg = (op <= 0.005f);
        final float opHi = zeroBg ? 0f : Math.min(0.95f, op + 0.14f);
        final int ac = cfg.accentColor;
        final int acR = Color.red(ac), acG = Color.green(ac), acB = Color.blue(ac);

        final float outerPad = Math.max(8f, Math.min(20f, fontPx * 0.55f));
        final float itemGap = (style == 1)
            ? Math.max(10f, fontPx * 0.72f)
            : (style == 3 ? Math.max(5f, fontPx * 0.30f) : Math.max(8f, fontPx * 0.45f));

        // Style 6 (YouTube / Twitch Limpio): panel background container
        if (style == 6 && !zeroBg) {
            mPaint.reset();
            mPaint.setAntiAlias(true);
            mPaint.setColor(Color.argb(Math.round(op * 255f), 15, 17, 24));
            mRect.set(2f, 2f, W - 2f, H - 2f);
            canvas.drawRoundRect(mRect, 14f, 14f, mPaint);
            mStrokePaint.reset();
            mStrokePaint.setAntiAlias(true);
            mStrokePaint.setStyle(Paint.Style.STROKE);
            mStrokePaint.setStrokeWidth(1.5f);
            mStrokePaint.setColor(Color.argb(Math.round(op * 36f), 255, 255, 255));
            canvas.drawRoundRect(mRect, 14f, 14f, mStrokePaint);
        }

        if (messages == null || messages.isEmpty()) return false;

        boolean animating = false;
        float cursorY = H - outerPad;

        // Draw bottom-up (newest at bottom), stopping cleanly before any message would clip at top!
        for (int i = messages.size() - 1; i >= 0; i--) {
            ChatMessage msg = messages.get(i);
            float ageMs = Math.max(0f, nowMs - msg.arrivedAtMs);
            float animT = Math.min(1f, ageMs / 280f);
            if (animT < 1f) animating = true;
            // Cubic ease-out
            float ease = 1f - (1f - animT) * (1f - animT) * (1f - animT);

            if (msg.isSystemStatus) {
                float h = drawStatusPill(canvas, msg, W, cursorY, outerPad, fontPx, ac, ease);
                cursorY -= (h + itemGap);
                if (cursorY < outerPad) break;
                continue;
            }

            CardMeasure m = measureCard(msg, W, outerPad, style, fontPx, ac, zeroBg, onImageReady);
            float cardTop = cursorY - m.totalHeight;
            // Never half-cut an older message at the top (always draw at least the newest message)
            if (cardTop < outerPad && i < messages.size() - 1) {
                break;
            }

            float slideDy = (1f - ease) * Math.min(26f, fontPx * 0.9f);
            int alphaLayer = Math.round(ease * 255f);
            int save = (alphaLayer < 255)
                ? canvas.saveLayerAlpha(0f, Math.max(0f, cardTop - 20f), W, H, alphaLayer)
                : canvas.save();
            canvas.translate(0f, slideDy);

            drawCard(canvas, msg, m, cardTop, W, outerPad, style, fontPx, op, opHi, zeroBg, ac, acR, acG, acB, onImageReady);

            canvas.restoreToCount(save);
            cursorY = cardTop - itemGap;
            if (cursorY < outerPad) break;
        }

        return animating || animatedEmotes > 0;
    }

    private float drawStatusPill(Canvas canvas, ChatMessage msg, int W, float bottomY,
                                 float outerPad, float fontPx, int ac, float ease) {
        float statusFont = Math.max(13f, Math.min(22f, fontPx * 0.72f));
        mTextPaint.reset();
        mTextPaint.setAntiAlias(true);
        mTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        mTextPaint.setTextSize(statusFont);
        mTextPaint.setColor(Color.rgb(226, 232, 240));
        String txt = msg.segments.isEmpty() ? msg.author : msg.segments.get(0).text;
        int maxW = Math.max(80, Math.round(W - outerPad * 2f - 36f));
        StaticLayout sl = StaticLayout.Builder.obtain(txt, 0, txt.length(), mTextPaint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build();
        float padX = 14f, padY = 8f;
        float pillW = Math.min(W - outerPad * 2f, sl.getWidth() + padX * 2f + 16f);
        float pillH = sl.getHeight() + padY * 2f;
        float topY = bottomY - pillH;

        mPaint.reset();
        mPaint.setAntiAlias(true);
        mPaint.setColor(Color.argb(Math.round(ease * 185f), 15, 23, 42));
        mRect.set(outerPad, topY, outerPad + pillW, bottomY);
        canvas.drawRoundRect(mRect, pillH * 0.5f, pillH * 0.5f, mPaint);

        mStrokePaint.reset();
        mStrokePaint.setAntiAlias(true);
        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeWidth(1.5f);
        mStrokePaint.setColor(Color.argb(Math.round(ease * 160f), Color.red(ac), Color.green(ac), Color.blue(ac)));
        canvas.drawRoundRect(mRect, pillH * 0.5f, pillH * 0.5f, mStrokePaint);

        // Live dot
        mPaint.setColor(ac);
        canvas.drawCircle(outerPad + 14f, topY + pillH * 0.5f, 4.5f, mPaint);

        canvas.save();
        canvas.translate(outerPad + 25f, topY + padY);
        sl.draw(canvas);
        canvas.restore();
        return pillH;
    }

    private static final class CardMeasure {
        boolean showAvatar;
        boolean stackedHeader; // author on its own row above message
        boolean floatingPill;  // style 1 floating pill above card
        float avatarSize;
        float padX, padTop, padBottom;
        float pillHeight;
        float headerHeight;
        float cardLeft, cardRight, cardHeight;
        float textLeft;
        StaticLayout bodyLayout;
        float totalHeight;
    }

    private CardMeasure measureCard(ChatMessage msg, int W, float outerPad, int style,
                                    float fontPx, int ac, boolean zeroBg, Runnable onImageReady) {
        CardMeasure m = new CardMeasure();
        m.floatingPill = (style == 1);
        m.showAvatar = (style != 1 && style != 8);
        m.stackedHeader = (style == 1 || style == 4 || style == 8 || style == 9);
        m.avatarSize = m.showAvatar ? Math.max(20f, fontPx * (style == 3 || style == 6 ? 1.25f : 1.45f)) : 0f;

        if (style == 3 || zeroBg) {
            m.padX = Math.max(4f, fontPx * 0.25f);
            m.padTop = Math.max(3f, fontPx * 0.16f);
            m.padBottom = Math.max(3f, fontPx * 0.16f);
        } else {
            m.padX = Math.max(10f, fontPx * 0.65f);
            m.padTop = Math.max(7f, fontPx * 0.45f);
            m.padBottom = Math.max(7f, fontPx * 0.45f);
        }

        if (m.floatingPill) {
            m.pillHeight = Math.max(20f, fontPx * 1.10f);
            m.padTop = m.pillHeight * 0.62f + Math.max(6f, fontPx * 0.25f);
        }

        m.cardLeft = outerPad;
        m.cardRight = W - outerPad;

        float avatarGap = m.showAvatar ? Math.max(7f, fontPx * 0.42f) : 0f;
        float contentLeft;
        float contentRight;
        if (style == 9) {
            // Bubble sits to the right of the avatar
            contentLeft = m.cardLeft + (m.showAvatar ? m.avatarSize + avatarGap : 0f) + m.padX;
            contentRight = m.cardRight - m.padX;
        } else {
            contentLeft = m.cardLeft + m.padX + (m.showAvatar ? m.avatarSize + avatarGap : 0f);
            contentRight = m.cardRight - m.padX;
        }
        m.textLeft = contentLeft;
        int textMaxW = Math.max(60, Math.round(contentRight - contentLeft));

        boolean lightCard = (style == 5 && !zeroBg);
        int textColor = lightCard ? Color.rgb(59, 35, 74) : Color.rgb(248, 250, 252);
        int authorColor = lightCard ? Color.rgb(190, 24, 93)
            : (msg.authorColor != 0 ? msg.authorColor : ac);

        mTextPaint.reset();
        mTextPaint.setAntiAlias(true);
        mTextPaint.setTextSize(fontPx);
        mTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF,
            (style == 3 || lightCard) ? Typeface.BOLD : Typeface.NORMAL));
        mTextPaint.setColor(textColor);
        if (style == 2 || style == 3 || zeroBg) {
            mTextPaint.setShadowLayer(Math.max(3f, fontPx * 0.18f), 0f, 1.5f, Color.argb(245, 0, 0, 0));
        }

        int emoteSize = Math.max(18, Math.round(fontPx * 1.35f));
        SpannableStringBuilder ssb = new SpannableStringBuilder();

        if (!m.stackedHeader) {
            // Inline badge + author + message
            if (hasPlatform(msg)) {
                BitmapDrawable icon = new BitmapDrawable(android.content.res.Resources.getSystem(),
                    platformIcon(msg.platform, Math.max(12, Math.round(fontPx * rasterScale))));
                icon.setFilterBitmap(true);
                icon.setBounds(0, 0, Math.round(fontPx), Math.round(fontPx));
                ssb.append("\uFFFC");
                ssb.setSpan(new CenteredEmoteSpan(icon), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.append(" ");
            }
            if (!msg.badge.isEmpty()) {
                int bStart = ssb.length();
                ssb.append("[").append(msg.badge).append("] ");
                ssb.setSpan(new StyleSpan(Typeface.BOLD), bStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new ForegroundColorSpan(ac), bStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (!msg.author.isEmpty()) {
                int aStart = ssb.length();
                ssb.append(displayAuthor(msg)).append(": ");
                ssb.setSpan(new StyleSpan(Typeface.BOLD), aStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new ForegroundColorSpan(authorColor), aStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }

        for (Segment seg : msg.segments) {
            if (seg.emoteUrl != null && !seg.emoteUrl.isEmpty()) {
                NativeChatImages.Image image = NativeChatImages.get(seg.emoteUrl, false, onImageReady);
                if (image != null) {
                    float ratio = (float) image.width / Math.max(1, image.height);
                    int ew = Math.max(12, Math.min(emoteSize * 3, Math.round(emoteSize * ratio)));
                    Drawable bd = new EmoteDrawable(image);
                    bd.setBounds(0, 0, ew, emoteSize);
                    int sStart = ssb.length();
                    ssb.append("\uFFFC");
                    ssb.setSpan(new CenteredEmoteSpan(bd), sStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.append(" ");
                    continue;
                }
            }
            if (seg.text != null && !seg.text.isEmpty()) {
                ssb.append(seg.text);
            }
        }
        if (ssb.length() == 0) ssb.append(" ");

        m.bodyLayout = StaticLayout.Builder.obtain(ssb, 0, ssb.length(), mTextPaint, textMaxW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(fontPx * 0.16f, 1.0f)
            .setIncludePad(false)
            .build();

        if (m.stackedHeader && !m.floatingPill) {
            m.headerHeight = Math.max(16f, fontPx * 0.98f);
        } else {
            m.headerHeight = 0f;
        }

        float innerH = m.headerHeight + m.bodyLayout.getHeight();
        if (m.showAvatar && style != 9) {
            innerH = Math.max(innerH, m.avatarSize);
        }
        m.cardHeight = m.padTop + innerH + m.padBottom;
        m.totalHeight = m.cardHeight + (m.floatingPill ? m.pillHeight * 0.45f : 0f);
        return m;
    }

    private void drawCard(Canvas canvas, ChatMessage msg, CardMeasure m, float topY,
                          int W, float outerPad, int style, float fontPx,
                          float op, float opHi, boolean zeroBg,
                          int ac, int acR, int acG, int acB, Runnable onImageReady) {
        final float cardTop = topY + (m.floatingPill ? m.pillHeight * 0.45f : 0f);
        final float cardBottom = cardTop + m.cardHeight;
        final float avatarGap = m.showAvatar ? Math.max(7f, fontPx * 0.42f) : 0f;
        final float bubbleLeft = (style == 9)
            ? (m.cardLeft + (m.showAvatar ? m.avatarSize + avatarGap : 0f))
            : m.cardLeft;
        final float bubbleRight = (style == 9)
            ? Math.min(m.cardRight, bubbleLeft + m.padX * 2f + Math.max(measureHeaderWidth(msg, fontPx), getMaxLineWidth(m.bodyLayout)))
            : m.cardRight;

        // 1. Background + Border (100% skipped when zeroBg or style == 3!)
        if (!zeroBg && style != 3) {
            mPaint.reset();
            mPaint.setAntiAlias(true);
            mStrokePaint.reset();
            mStrokePaint.setAntiAlias(true);
            mStrokePaint.setStyle(Paint.Style.STROKE);

            if (style == 0) {
                // Aurora Neon (Gaming Pro)
                mRect.set(bubbleLeft, cardTop, bubbleRight, cardBottom);
                mPaint.setShader(new LinearGradient(bubbleLeft, cardTop, bubbleRight, cardBottom,
                    Color.argb(Math.round(opHi * 255f), 12, 17, 32),
                    Color.argb(Math.round(op * 255f), 18, 24, 44), Shader.TileMode.CLAMP));
                canvas.drawRoundRect(mRect, 12f, 12f, mPaint);
                mPaint.setShader(null);
                // Accent left bar
                mPaint.setColor(ac);
                mRect.set(bubbleLeft, cardTop + 3f, bubbleLeft + 4.5f, cardBottom - 3f);
                canvas.drawRoundRect(mRect, 3f, 3f, mPaint);
                // Soft accent border
                mRect.set(bubbleLeft, cardTop, bubbleRight, cardBottom);
                mStrokePaint.setStrokeWidth(1.5f);
                mStrokePaint.setColor(Color.argb(Math.round(op * 115f), acR, acG, acB));
                canvas.drawRoundRect(mRect, 12f, 12f, mStrokePaint);
            } else if (style == 1) {
                // Floating Name (Top Streamer)
                mRect.set(bubbleLeft, cardTop, bubbleRight, cardBottom);
                mPaint.setColor(Color.argb(Math.round(opHi * 255f), 13, 16, 26));
                drawCustomCorners(canvas, mRect, 4f, 16f, 16f, 16f, mPaint);
                mStrokePaint.setStrokeWidth(1.2f);
                mStrokePaint.setColor(Color.argb(Math.round(op * 55f), 255, 255, 255));
                drawCustomCorners(canvas, mRect, 4f, 16f, 16f, 16f, mStrokePaint);
            } else if (style == 2) {
                // Cristal Frosted (Glassmorphism)
                mRect.set(bubbleLeft, cardTop, bubbleRight, cardBottom);
                mPaint.setShader(new LinearGradient(bubbleLeft, cardTop, bubbleRight, cardBottom,
                    Color.argb(Math.round(op * 62f), 255, 255, 255),
                    Color.argb(Math.round(op * 28f), 255, 255, 255), Shader.TileMode.CLAMP));
                canvas.drawRoundRect(mRect, 16f, 16f, mPaint);
                mPaint.setShader(null);
                mStrokePaint.setStrokeWidth(1.5f);
                mStrokePaint.setColor(Color.argb(Math.round(Math.min(1f, op * 0.55f + 0.1f) * 255f), 255, 255, 255));
                canvas.drawRoundRect(mRect, 16f, 16f, mStrokePaint);
            } else if (style == 4) {
                // Esports HUD (Cyber Clean — diagonal top-right cut)
                float cut = Math.min(18f, m.cardHeight * 0.35f);
                mPath.reset();
                mPath.moveTo(bubbleLeft, cardTop);
                mPath.lineTo(bubbleRight - cut, cardTop);
                mPath.lineTo(bubbleRight, cardTop + cut);
                mPath.lineTo(bubbleRight, cardBottom);
                mPath.lineTo(bubbleLeft, cardBottom);
                mPath.close();
                mPaint.setShader(new LinearGradient(bubbleLeft, cardTop, bubbleRight, cardTop,
                    Color.argb(Math.round(opHi * 255f), 14, 18, 30),
                    Color.argb(Math.round(op * 255f), 10, 13, 22), Shader.TileMode.CLAMP));
                canvas.drawPath(mPath, mPaint);
                mPaint.setShader(null);
                mStrokePaint.setStrokeWidth(1.5f);
                mStrokePaint.setColor(Color.argb(Math.round(op * 140f), acR, acG, acB));
                canvas.drawPath(mPath, mStrokePaint);
                // Bold accent left stripe
                mPaint.setColor(ac);
                canvas.drawRect(bubbleLeft, cardTop, bubbleLeft + 4.5f, cardBottom, mPaint);
            } else if (style == 5) {
                // Kawaii / VTuber Soft
                mRect.set(bubbleLeft, cardTop, bubbleRight, cardBottom);
                mPaint.setColor(Color.argb(Math.round(opHi * 255f), 255, 248, 253));
                canvas.drawRoundRect(mRect, 20f, 20f, mPaint);
                mStrokePaint.setStrokeWidth(2.2f);
                mStrokePaint.setColor(Color.argb(Math.round(op * 180f), acR, acG, acB));
                canvas.drawRoundRect(mRect, 20f, 20f, mStrokePaint);
            } else if (style == 6) {
                // YouTube / Twitch Limpio row tint
                mRect.set(bubbleLeft, cardTop, bubbleRight, cardBottom);
                mPaint.setColor(Color.argb(Math.round(op * 18f), 255, 255, 255));
                canvas.drawRoundRect(mRect, 8f, 8f, mPaint);
            } else if (style == 7) {
                // Neon Gradient (RGB Glow)
                mRect.set(bubbleLeft, cardTop, bubbleRight, cardBottom);
                mPaint.setColor(Color.argb(Math.round(opHi * 255f), 13, 14, 26));
                canvas.drawRoundRect(mRect, 14f, 14f, mPaint);
                mStrokePaint.setStrokeWidth(2.4f);
                mStrokePaint.setShader(new LinearGradient(bubbleLeft, cardTop, bubbleRight, cardBottom,
                    new int[]{ac, Color.rgb(168, 85, 247), Color.rgb(236, 72, 153)},
                    null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(mRect, 14f, 14f, mStrokePaint);
                mStrokePaint.setShader(null);
            } else if (style == 8) {
                // Podcast / Estudio Pro
                mRect.set(bubbleLeft, cardTop, bubbleRight, cardBottom);
                mPaint.setColor(Color.argb(Math.round(opHi * 255f), 15, 23, 42));
                canvas.drawRoundRect(mRect, 6f, 6f, mPaint);
                mPaint.setColor(ac);
                canvas.drawRect(bubbleLeft, cardTop, bubbleLeft + 4f, cardBottom, mPaint);
            } else {
                // 9: Chat Bubbles (App Style)
                mRect.set(bubbleLeft, cardTop, bubbleRight, cardBottom);
                mPaint.setShader(new LinearGradient(bubbleLeft, cardTop, bubbleRight, cardBottom,
                    Color.argb(Math.round(opHi * 255f), 24, 30, 48),
                    Color.argb(Math.round(op * 255f), 17, 22, 36), Shader.TileMode.CLAMP));
                drawCustomCorners(canvas, mRect, 18f, 18f, 18f, 4f, mPaint);
                mPaint.setShader(null);
                mStrokePaint.setStrokeWidth(1.2f);
                mStrokePaint.setColor(Color.argb(Math.round(op * 55f), 255, 255, 255));
                drawCustomCorners(canvas, mRect, 18f, 18f, 18f, 4f, mStrokePaint);
            }
        }

        // 2. Avatar (proportional to fontPx!)
        if (m.showAvatar) {
            float avLeft = (style == 9) ? m.cardLeft : (bubbleLeft + m.padX);
            float avTop = (style == 9) ? (cardBottom - m.avatarSize) : (cardTop + m.padTop);
            Bitmap av = getImageOrFetch(msg.avatarUrl, true, onImageReady);
            mRect.set(avLeft, avTop, avLeft + m.avatarSize, avTop + m.avatarSize);
            if (av != null && !av.isRecycled()) {
                canvas.drawBitmap(av, null, mRect, mAvatarPaint);
            } else {
                mPaint.reset();
                mPaint.setAntiAlias(true);
                mPaint.setColor(msg.authorColor != 0 ? msg.authorColor : ac);
                float r = m.avatarSize * 0.5f;
                if (style == 4) {
                    canvas.drawRoundRect(mRect, 6f, 6f, mPaint);
                } else {
                    canvas.drawCircle(avLeft + r, avTop + r, r, mPaint);
                }
                String ini = msg.author.length() >= 2
                    ? msg.author.substring(0, 2).toUpperCase()
                    : (msg.author.isEmpty() ? "?" : msg.author.toUpperCase());
                mBadgeTextPaint.reset();
                mBadgeTextPaint.setAntiAlias(true);
                mBadgeTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
                mBadgeTextPaint.setTextSize(m.avatarSize * 0.44f);
                mBadgeTextPaint.setColor(Color.WHITE);
                mBadgeTextPaint.setTextAlign(Paint.Align.CENTER);
                Paint.FontMetrics fm = mBadgeTextPaint.getFontMetrics();
                float cy = avTop + r - (fm.ascent + fm.descent) * 0.5f;
                canvas.drawText(ini, avLeft + r, cy, mBadgeTextPaint);
            }
            if (style == 5 && !zeroBg) {
                mStrokePaint.reset();
                mStrokePaint.setAntiAlias(true);
                mStrokePaint.setStyle(Paint.Style.STROKE);
                mStrokePaint.setStrokeWidth(2f);
                mStrokePaint.setColor(Color.WHITE);
                canvas.drawCircle(avLeft + m.avatarSize * 0.5f, avTop + m.avatarSize * 0.5f, m.avatarSize * 0.5f, mStrokePaint);
            }
        }

        // 3. Floating name pill (Style 1) OR Stacked header row (Styles 4, 8, 9)
        if (m.floatingPill) {
            drawFloatingAuthorPill(canvas, msg, bubbleLeft + 10f, topY, m.pillHeight, fontPx, ac, acR, acG, acB, bubbleRight - 4);
        } else if (m.stackedHeader) {
            drawStackedHeader(canvas, msg, m.textLeft, cardTop + m.padTop, style, fontPx, ac, zeroBg, m.cardRight - m.padX);
        }

        // 4. Message body text + inline emojis (StaticLayout)
        float bodyTop = cardTop + m.padTop + m.headerHeight;
        canvas.save();
        canvas.translate(m.textLeft, bodyTop);
        m.bodyLayout.draw(canvas);
        canvas.restore();
    }

    private void drawFloatingAuthorPill(Canvas canvas, ChatMessage msg, float leftX, float topY,
                                        float pillH, float fontPx, int ac, int acR, int acG, int acB, float rightX) {
        float nameSize = Math.max(11f, fontPx * 0.72f);
        mAuthorPaint.reset();
        mAuthorPaint.setAntiAlias(true);
        mAuthorPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        mAuthorPaint.setTextSize(nameSize);
        mAuthorPaint.setColor(Color.rgb(9, 13, 22));

        float iconWidth = hasPlatform(msg) ? nameSize + 5 : 0;
        float padX = Math.max(8f, fontPx * 0.50f);
        String label = TextUtils.ellipsize((!msg.badge.isEmpty() ? (msg.badge + " · ") : "") + displayAuthor(msg),
            mAuthorPaint, Math.max(1, rightX - leftX - padX * 2 - iconWidth), TextUtils.TruncateAt.END).toString();
        float tw = mAuthorPaint.measureText(label);
        float pillW = tw + padX * 2f + iconWidth;

        mPaint.reset();
        mPaint.setAntiAlias(true);
        mPaint.setShader(new LinearGradient(leftX, topY, leftX + pillW, topY + pillH,
            ac, Color.argb(225, Math.min(255, acR + 30), Math.min(255, acG + 30), Math.min(255, acB + 30)),
            Shader.TileMode.CLAMP));
        mRect.set(leftX, topY, leftX + pillW, topY + pillH);
        canvas.drawRoundRect(mRect, pillH * 0.5f, pillH * 0.5f, mPaint);
        mPaint.setShader(null);

        Paint.FontMetrics fm = mAuthorPaint.getFontMetrics();
        float cy = topY + pillH * 0.5f - (fm.ascent + fm.descent) * 0.5f;
        drawPlatform(canvas, msg, leftX + padX, topY + (pillH - nameSize) * 0.5f, nameSize);
        canvas.drawText(label, leftX + padX + iconWidth, cy, mAuthorPaint);
    }

    private void drawStackedHeader(Canvas canvas, ChatMessage msg, float x, float topY,
                                   int style, float fontPx, int ac, boolean zeroBg, float rightX) {
        float curX = x;
        float rowH = Math.max(16f, fontPx * 0.90f);
        curX += drawPlatform(canvas, msg, curX, topY, rowH);
        if (!msg.badge.isEmpty()) {
            float bSize = Math.max(10f, fontPx * 0.55f);
            mBadgeTextPaint.reset();
            mBadgeTextPaint.setAntiAlias(true);
            mBadgeTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            mBadgeTextPaint.setTextSize(bSize);
            mBadgeTextPaint.setTextAlign(Paint.Align.LEFT);
            float bw = mBadgeTextPaint.measureText(msg.badge) + 10f;
            float bh = bSize + 5f;
            float by = topY + (rowH - bh) * 0.5f;
            mBadgePaint.reset();
            mBadgePaint.setAntiAlias(true);
            mBadgePaint.setColor(style == 8 ? Color.argb(40, 255, 255, 255) : ac);
            mRect.set(curX, by, curX + bw, by + bh);
            canvas.drawRoundRect(mRect, style == 9 ? bh * 0.5f : 4f, style == 9 ? bh * 0.5f : 4f, mBadgePaint);

            mBadgeTextPaint.setColor(style == 8 ? Color.rgb(226, 232, 240) : Color.rgb(9, 13, 22));
            Paint.FontMetrics bfm = mBadgeTextPaint.getFontMetrics();
            canvas.drawText(msg.badge, curX + 5f, by + bh * 0.5f - (bfm.ascent + bfm.descent) * 0.5f, mBadgeTextPaint);
            curX += bw + 6f;
        }
        float nameSize = Math.max(11f, fontPx * 0.78f);
        mAuthorPaint.reset();
        mAuthorPaint.setAntiAlias(true);
        mAuthorPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        mAuthorPaint.setTextSize(nameSize);
        mAuthorPaint.setColor(msg.authorColor != 0 ? msg.authorColor : ac);
        if (zeroBg) {
            mAuthorPaint.setShadowLayer(3f, 0f, 1.5f, Color.BLACK);
        }
        String name = (style == 4 || style == 8) ? displayAuthor(msg).toUpperCase() : displayAuthor(msg);
        name = TextUtils.ellipsize(name, mAuthorPaint, Math.max(1, rightX - curX), TextUtils.TruncateAt.END).toString();
        Paint.FontMetrics fm = mAuthorPaint.getFontMetrics();
        canvas.drawText(name, curX, topY + rowH * 0.5f - (fm.ascent + fm.descent) * 0.5f, mAuthorPaint);
    }

    private float measureHeaderWidth(ChatMessage msg, float fontPx) {
        mAuthorPaint.reset();
        mAuthorPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        mAuthorPaint.setTextSize(Math.max(11f, fontPx * 0.78f));
        float w = mAuthorPaint.measureText(displayAuthor(msg));
        if (hasPlatform(msg)) w += Math.max(16f, fontPx * 0.9f) + 5;
        if (!msg.badge.isEmpty()) w += fontPx * 2.4f;
        return w + 8f;
    }

    private static float getMaxLineWidth(StaticLayout sl) {
        float max = 0f;
        for (int i = 0; i < sl.getLineCount(); i++) {
            float lw = sl.getLineWidth(i);
            if (lw > max) max = lw;
        }
        return max;
    }

    private void drawCustomCorners(Canvas canvas, RectF rect, float tl, float tr, float br, float bl, Paint paint) {
        mPath.reset();
        mPath.addRoundRect(rect, new float[]{tl, tl, tr, tr, br, br, bl, bl}, Path.Direction.CW);
        canvas.drawPath(mPath, paint);
    }
}
