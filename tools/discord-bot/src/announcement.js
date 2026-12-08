// The info post of the announcements channel, made from config/announcement.json so it can be updated without code.

const LIMITS = { title: 256, description: 4096, fieldName: 256, fieldValue: 1024, fields: 25, footer: 2048, total: 6000 };

/**
 * Checks the announcement against Discord's embed limits and turns it into embed data.
 * @returns {{embed: object, problems: string[]}}
 */
export function buildAnnouncement(announcement) {
  const problems = [];
  const check = (text, limit, what) => {
    if (typeof text !== 'string' || text.length === 0) problems.push(`${what} is empty`);
    else if (text.length > limit) problems.push(`${what} is ${text.length} characters, Discord allows ${limit}`);
  };

  check(announcement.title, LIMITS.title, 'title');
  check(announcement.description, LIMITS.description, 'description');
  const fields = announcement.fields ?? [];
  if (fields.length > LIMITS.fields) problems.push(`${fields.length} fields, Discord allows ${LIMITS.fields}`);
  fields.forEach((field, i) => {
    check(field.name, LIMITS.fieldName, `field ${i + 1} name`);
    check(field.value, LIMITS.fieldValue, `field ${i + 1} value`);
  });
  if (announcement.footer) check(announcement.footer, LIMITS.footer, 'footer');

  const total = [announcement.title, announcement.description, announcement.footer ?? '', ...fields.flatMap(f => [f.name, f.value])]
    .reduce((sum, text) => sum + (text?.length ?? 0), 0);
  if (total > LIMITS.total) problems.push(`${total} characters in all, Discord allows ${LIMITS.total}`);

  const color = /^#[0-9a-fA-F]{6}$/.test(announcement.color ?? '') ? parseInt(announcement.color.slice(1), 16) : 0x2bb3a3;
  const embed = {
    title: announcement.title,
    description: announcement.description,
    color,
    fields: fields.map(field => ({ name: field.name, value: field.value })),
    footer: announcement.footer ? { text: announcement.footer } : undefined,
    timestamp: new Date().toISOString(),
  };
  return { embed, problems };
}
