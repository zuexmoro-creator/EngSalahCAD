#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include <stdarg.h>
#include <stdio.h>
#include <math.h>
#include <android/log.h>

#include "dwg.h"
#include "dwg_api.h"

#define TAG "EngSalahCAD-Native"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

typedef struct
{
  char *buf;
  size_t len;
  size_t cap;
} StrBuf;

static void
sb_init (StrBuf *sb)
{
  sb->cap = 4096;
  sb->len = 0;
  sb->buf = (char *)malloc (sb->cap);
  sb->buf[0] = '\0';
}

static void
sb_ensure (StrBuf *sb, size_t extra)
{
  if (sb->len + extra + 1 > sb->cap)
    {
      while (sb->len + extra + 1 > sb->cap)
        sb->cap *= 2;
      sb->buf = (char *)realloc (sb->buf, sb->cap);
    }
}

static void
sb_append (StrBuf *sb, const char *s)
{
  size_t n = strlen (s);
  sb_ensure (sb, n);
  memcpy (sb->buf + sb->len, s, n + 1);
  sb->len += n;
}

static void
sb_append_fmt (StrBuf *sb, const char *fmt, ...)
{
  char tmp[512];
  va_list ap;
  va_start (ap, fmt);
  vsnprintf (tmp, sizeof (tmp), fmt, ap);
  va_end (ap);
  sb_append (sb, tmp);
}

/* Append a JSON-escaped string (quotes included). */
static void
sb_append_json_string (StrBuf *sb, const char *s)
{
  sb_append (sb, "\"");
  if (s)
    {
      for (const unsigned char *p = (const unsigned char *)s; *p; p++)
        {
          switch (*p)
            {
            case '"': sb_append (sb, "\\\""); break;
            case '\\': sb_append (sb, "\\\\"); break;
            case '\n': sb_append (sb, "\\n"); break;
            case '\r': sb_append (sb, "\\r"); break;
            case '\t': sb_append (sb, "\\t"); break;
            default:
              if (*p < 0x20)
                sb_append_fmt (sb, "\\u%04x", *p);
              else
                {
                  char c[2] = { (char)*p, 0 };
                  sb_append (sb, c);
                }
            }
        }
    }
  sb_append (sb, "\"");
}

/* --- unique layer name tracking (linear scan, small drawings-friendly) --- */
#define MAX_LAYERS 4096
typedef struct
{
  char *names[MAX_LAYERS];
  int colors[MAX_LAYERS];
  unsigned int rgbs[MAX_LAYERS];
  int count;
} LayerSet;

static void
layerset_init (LayerSet *ls)
{
  ls->count = 0;
}

static void
layerset_add (LayerSet *ls, const char *name, int color, unsigned int rgb)
{
  if (!name)
    name = "0";
  for (int i = 0; i < ls->count; i++)
    {
      if (strcmp (ls->names[i], name) == 0)
        return;
    }
  if (ls->count < MAX_LAYERS)
    {
      ls->names[ls->count] = strdup (name);
      ls->colors[ls->count] = color;
      ls->rgbs[ls->count] = rgb;
      ls->count++;
    }
}

static void
layerset_free (LayerSet *ls)
{
  for (int i = 0; i < ls->count; i++)
    free (ls->names[i]);
}

static const char *
entity_layer_name (Dwg_Object *obj, int *out_error)
{
  Dwg_Object_Entity *ent = obj->tio.entity;
  if (!ent || !ent->layer)
    return "0";
  int error = 0;
  char *name = dwg_ref_get_table_name (ent->layer, &error);
  if (out_error)
    *out_error = error;
  if (error || !name)
    return "0";
  return name;
}

static int
entity_color_index (Dwg_Object *obj)
{
  Dwg_Object_Entity *ent = obj->tio.entity;
  if (!ent)
    return 256; /* BYLAYER */
  return (int)ent->color.index;
}

/* Packs as 0x00RRGGBB, defaulting to a visible dark grey for BYLAYER/BYBLOCK. */
static unsigned int
entity_rgb (int color_index)
{
  if (color_index <= 0 || color_index > 255)
    return 0x202020u;
  return (unsigned int)dwg_rgb_palette_index ((BITCODE_BS)color_index);
}

static void
emit_entities (Dwg_Data *dwg, StrBuf *out, LayerSet *layers)
{
  int first = 1;
  for (BITCODE_BL i = 0; i < dwg->num_objects; i++)
    {
      Dwg_Object *obj = &dwg->object[i];
      if (!obj->tio.entity)
        continue;

      const char *layer_name;
      int color = entity_color_index (obj);
      unsigned int rgb = entity_rgb (color);

      switch (obj->fixedtype)
        {
        case DWG_TYPE_LINE:
          {
            Dwg_Entity_LINE *e = obj->tio.entity->tio.LINE;
            layer_name = entity_layer_name (obj, NULL);
            layerset_add (layers, layer_name, color, rgb);
            if (!first) sb_append (out, ",");
            first = 0;
            sb_append (out, "{\"type\":\"LINE\",\"layer\":");
            sb_append_json_string (out, layer_name);
            sb_append_fmt (out,
                ",\"rgb\":%u,\"x1\":%.6f,\"y1\":%.6f,\"z1\":%.6f,"
                "\"x2\":%.6f,\"y2\":%.6f,\"z2\":%.6f}",
                rgb, e->start.x, e->start.y, e->start.z,
                e->end.x, e->end.y, e->end.z);
            break;
          }
        case DWG_TYPE_CIRCLE:
          {
            Dwg_Entity_CIRCLE *e = obj->tio.entity->tio.CIRCLE;
            layer_name = entity_layer_name (obj, NULL);
            layerset_add (layers, layer_name, color, rgb);
            if (!first) sb_append (out, ",");
            first = 0;
            sb_append (out, "{\"type\":\"CIRCLE\",\"layer\":");
            sb_append_json_string (out, layer_name);
            sb_append_fmt (out,
                ",\"rgb\":%u,\"cx\":%.6f,\"cy\":%.6f,\"cz\":%.6f,\"r\":%.6f}",
                rgb, e->center.x, e->center.y, e->center.z, e->radius);
            break;
          }
        case DWG_TYPE_ARC:
          {
            Dwg_Entity_ARC *e = obj->tio.entity->tio.ARC;
            layer_name = entity_layer_name (obj, NULL);
            layerset_add (layers, layer_name, color, rgb);
            if (!first) sb_append (out, ",");
            first = 0;
            sb_append (out, "{\"type\":\"ARC\",\"layer\":");
            sb_append_json_string (out, layer_name);
            sb_append_fmt (out,
                ",\"rgb\":%u,\"cx\":%.6f,\"cy\":%.6f,\"cz\":%.6f,\"r\":%.6f,"
                "\"a1\":%.6f,\"a2\":%.6f}",
                rgb, e->center.x, e->center.y, e->center.z, e->radius,
                e->start_angle * 180.0 / M_PI, e->end_angle * 180.0 / M_PI);
            break;
          }
        case DWG_TYPE_LWPOLYLINE:
          {
            Dwg_Entity_LWPOLYLINE *e = obj->tio.entity->tio.LWPOLYLINE;
            layer_name = entity_layer_name (obj, NULL);
            layerset_add (layers, layer_name, color, rgb);
            if (!first) sb_append (out, ",");
            first = 0;
            sb_append (out, "{\"type\":\"LWPOLYLINE\",\"layer\":");
            sb_append_json_string (out, layer_name);
            sb_append_fmt (out, ",\"rgb\":%u,\"closed\":%s,\"elevation\":%.6f,\"points\":[",
                rgb, (e->flag & 512) ? "true" : "false", e->elevation);
            for (BITCODE_BL p = 0; p < e->num_points; p++)
              {
                if (p > 0) sb_append (out, ",");
                sb_append_fmt (out, "[%.6f,%.6f]", e->points[p].x, e->points[p].y);
              }
            sb_append (out, "]}");
            break;
          }
        case DWG_TYPE_TEXT:
          {
            Dwg_Entity_TEXT *e = obj->tio.entity->tio.TEXT;
            layer_name = entity_layer_name (obj, NULL);
            layerset_add (layers, layer_name, color, rgb);
            if (!first) sb_append (out, ",");
            first = 0;
            sb_append (out, "{\"type\":\"TEXT\",\"layer\":");
            sb_append_json_string (out, layer_name);
            sb_append_fmt (out, ",\"rgb\":%u,\"x\":%.6f,\"y\":%.6f,\"z\":%.6f,\"h\":%.6f,\"text\":",
                rgb, e->ins_pt.x, e->ins_pt.y, e->elevation, e->height);
            sb_append_json_string (out, e->text_value ? e->text_value : "");
            sb_append (out, "}");
            break;
          }
        default:
          break;
        }
    }
}

static jstring
build_result_json (JNIEnv *env, Dwg_Data *dwg)
{
  StrBuf out;
  LayerSet layers;
  sb_init (&out);
  layerset_init (&layers);

  sb_append (&out, "{\"entities\":[");
  emit_entities (dwg, &out, &layers);
  sb_append (&out, "],\"layers\":[");
  for (int i = 0; i < layers.count; i++)
    {
      if (i > 0) sb_append (&out, ",");
      sb_append (&out, "{\"name\":");
      sb_append_json_string (&out, layers.names[i]);
      sb_append_fmt (&out, ",\"color\":%d,\"rgb\":%u}", layers.colors[i], layers.rgbs[i]);
    }
  sb_append (&out, "]}");

  jstring result = (*env)->NewStringUTF (env, out.buf);
  layerset_free (&layers);
  free (out.buf);
  return result;
}

JNIEXPORT jstring JNICALL
Java_com_engsalah_cad_parser_DwgParser_nativeParse (JNIEnv *env, jobject thiz,
                                                      jstring jpath, jboolean isDxf)
{
  const char *path = (*env)->GetStringUTFChars (env, jpath, NULL);
  Dwg_Data dwg;
  memset (&dwg, 0, sizeof (Dwg_Data));

  int rc;
  if (isDxf)
    rc = dxf_read_file (path, &dwg);
  else
    rc = dwg_read_file (path, &dwg);

  (*env)->ReleaseStringUTFChars (env, jpath, path);

  if (rc >= DWG_ERR_CRITICAL)
    {
      LOGE ("read failed, rc=0x%x", rc);
      dwg_free (&dwg);
      return (*env)->NewStringUTF (env, "{\"error\":\"فشل في قراءة الملف (قد يكون تالف أو إصدار غير مدعوم)\"}");
    }

  jstring result = build_result_json (env, &dwg);
  dwg_free (&dwg);
  return result;
}
