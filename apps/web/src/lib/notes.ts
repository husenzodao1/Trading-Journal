/** Free day note schema (shared by /api/notes routes) */
import { z } from 'zod';

export const NoteSchema = z.object({
  day: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  title: z.string().max(120).default(''),
  body: z.string().max(20000).default(''),
  mood: z.string().max(60).nullable().optional(),
  tags: z.array(z.string().max(40)).max(30).default([]),
  screenshot_paths: z.array(z.string().max(300)).max(20).default([]),
});
