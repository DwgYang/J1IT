use crate::models::{NewPlace, PlaceCategory};

/// Parses an RFC 4180 CSV string (including quoted commas/newlines) into `NewPlace` items
/// ready for the lucky wheel.
pub fn parse_sheet_csv(csv_text: &str) -> Vec<NewPlace> {
    let rows = parse_csv_rows(csv_text);
    if rows.is_empty() {
        return Vec::new();
    }

    let headers: Vec<String> = rows[0].iter().map(|h| normalize_header(h)).collect();
    let idx_name = find_col(&headers, &["quan an", "ten quan", "name", "place", "dia diem"]);
    let idx_dish = find_col(&headers, &["mon an", "mon", "dish", "food"]);
    let idx_tag = find_col(
        &headers,
        &[
            "the loai",
            "hoat dong",
            "activity",
            "tag",
            "loai",
            "khong gian",
            "muc gia",
            "gia tien",
            "khung gio",
        ],
    );
    let idx_addr = find_col(&headers, &["dia chi", "address", "location"]);
    let idx_link = find_col(&headers, &["link rview", "link review", "link", "tiktok", "url"]);
    let idx_rating = find_col(&headers, &["danh gia", "rating", "score"]);
    let idx_visited = find_col(&headers, &["da di", "visited", "status"]);
    let idx_notes = find_col(&headers, &["chu thich", "ghi chu", "notes", "note"]);

    let name_col = idx_name.unwrap_or(0);
    let addr_col = idx_addr.unwrap_or(2);

    let mut places = Vec::new();
    for row in rows.iter().skip(1) {
        let name = clean_cell(row.get(name_col).map(String::as_str).unwrap_or(""));
        if name.is_empty() {
            continue;
        }

        let raw_addr = clean_cell(row.get(addr_col).map(String::as_str).unwrap_or(""));
        let address = if raw_addr.is_empty() {
            name.clone()
        } else {
            raw_addr
        };

        let dish = idx_dish
            .and_then(|i| row.get(i))
            .map(|s| clean_cell(s))
            .filter(|s| !s.is_empty());
        let tag = idx_tag
            .and_then(|i| row.get(i))
            .map(|s| clean_cell(s))
            .filter(|s| !s.is_empty());
        let raw_link = idx_link
            .and_then(|i| row.get(i))
            .map(|s| clean_cell(s))
            .filter(|s| !s.is_empty());
        let rating = idx_rating
            .and_then(|i| row.get(i))
            .map(|s| clean_cell(s))
            .filter(|s| !s.is_empty());
        let visited = idx_visited
            .and_then(|i| row.get(i))
            .map(|s| clean_cell(s))
            .filter(|s| !s.is_empty());
        let extra_note = idx_notes
            .and_then(|i| row.get(i))
            .map(|s| clean_cell(s))
            .filter(|s| !s.is_empty());

        let category =
            classify_food_or_drink(&name, dish.as_deref(), tag.as_deref(), extra_note.as_deref());

        let mut note_parts = Vec::new();
        if let Some(d) = dish {
            note_parts.push(format!("Món: {d}"));
        }
        if let Some(t) = tag {
            if !t.chars().all(|c| c.is_ascii_digit() || c == '.' || c == ',') {
                note_parts.push(format!("Tag: {t}"));
            }
        }
        if let Some(r) = rating {
            if r != "0" {
                note_parts.push(format!("Đánh giá: {r}/5"));
            }
        }
        if let Some(v) = visited {
            note_parts.push(v);
        }
        if let Some(n) = extra_note {
            note_parts.push(n);
        }

        let tiktok_url = raw_link.filter(|u| !u.is_empty());
        let notes = if note_parts.is_empty() {
            None
        } else {
            Some(note_parts.join(" • "))
        };

        places.push(NewPlace {
            name,
            address,
            latitude: 0.0,
            longitude: 0.0,
            category,
            image_path: None,
            tiktok_url,
            facebook_url: None,
            notes,
        });
    }

    places
}

fn classify_food_or_drink(
    name: &str,
    dish: Option<&str>,
    tag: Option<&str>,
    notes: Option<&str>,
) -> PlaceCategory {
    let combined = format!(
        "{} {} {} {}",
        name.to_lowercase(),
        dish.unwrap_or("").to_lowercase(),
        tag.unwrap_or("").to_lowercase(),
        notes.unwrap_or("").to_lowercase()
    );
    let hangout_keywords = [
        "cà phê",
        "ca phe",
        "cafe",
        "coffee",
        "trà",
        "tra sua",
        "milk tea",
        "matcha",
        "sinh tố",
        "sinh to",
        "nước ép",
        "nuoc ep",
        "dừa",
        "coco",
        "juice",
        "smoothie",
        "nước mía",
        "bar",
        "pub",
        "lounge",
        "bia",
        "bida",
        "bowling",
        "karaoke",
        "xem phim",
        "rạp phim",
        "rap phim",
        "cinema",
        "công viên",
        "cong vien",
        "bảo tàng",
        "bao tang",
        "boardgame",
        "board game",
        "gaming",
        "du lịch",
        "du lich",
        "chill",
        "hồ bơi",
        "ho boi",
        "thể thao",
        "the thao",
        "đi chơi",
        "di choi",
        "vui chơi",
        "vui choi",
    ];
    if hangout_keywords.iter().any(|kw| combined.contains(kw)) {
        PlaceCategory::Hangout
    } else {
        PlaceCategory::Food
    }
}

fn find_col(headers: &[String], candidates: &[&str]) -> Option<usize> {
    headers
        .iter()
        .position(|h| candidates.iter().any(|c| h == c || h.contains(c)))
}

fn clean_cell(s: &str) -> String {
    s.replace('\r', " ")
        .replace('\n', " ")
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

/// Normalizes Vietnamese diacritics and casing for flexible header matching.
fn normalize_header(s: &str) -> String {
    s.trim()
        .trim_start_matches('\u{feff}')
        .to_lowercase()
        .chars()
        .map(|c| match c {
            'à' | 'á' | 'ạ' | 'ả' | 'ã' | 'â' | 'ầ' | 'ấ' | 'ậ' | 'ẩ' | 'ẫ' | 'ă' | 'ằ' | 'ắ'
            | 'ặ' | 'ẳ' | 'ẵ' => 'a',
            'è' | 'é' | 'ẹ' | 'ẻ' | 'ẽ' | 'ê' | 'ề' | 'ế' | 'ệ' | 'ể' | 'ễ' => 'e',
            'ì' | 'í' | 'ị' | 'ỉ' | 'ĩ' => 'i',
            'ò' | 'ó' | 'ọ' | 'ỏ' | 'õ' | 'ô' | 'ồ' | 'ố' | 'ộ' | 'ổ' | 'ỗ' | 'ơ' | 'ờ' | 'ớ'
            | 'ợ' | 'ở' | 'ỡ' => 'o',
            'ù' | 'ú' | 'ụ' | 'ủ' | 'ũ' | 'ư' | 'ừ' | 'ứ' | 'ự' | 'ử' | 'ữ' => 'u',
            'ỳ' | 'ý' | 'ỵ' | 'ỷ' | 'ỹ' => 'y',
            'đ' => 'd',
            other => other,
        })
        .collect()
}

/// Parses RFC 4180 CSV text into rows of fields, preserving newlines inside quotes.
fn parse_csv_rows(input: &str) -> Vec<Vec<String>> {
    let mut rows: Vec<Vec<String>> = Vec::new();
    let mut current_row: Vec<String> = Vec::new();
    let mut current_field = String::new();
    let mut in_quotes = false;
    let mut chars = input.chars().peekable();

    while let Some(c) = chars.next() {
        if in_quotes {
            if c == '"' {
                if chars.peek() == Some(&'"') {
                    current_field.push('"');
                    chars.next();
                } else {
                    in_quotes = false;
                }
            } else {
                current_field.push(c);
            }
        } else {
            match c {
                '"' if current_field.is_empty() => {
                    in_quotes = true;
                }
                ',' => {
                    current_row.push(std::mem::take(&mut current_field));
                }
                '\n' => {
                    current_row.push(std::mem::take(&mut current_field));
                    if current_row.iter().any(|f| !f.trim().is_empty()) {
                        rows.push(std::mem::take(&mut current_row));
                    } else {
                        current_row.clear();
                    }
                }
                '\r' => {
                    if chars.peek() == Some(&'\n') {
                        chars.next();
                    }
                    current_row.push(std::mem::take(&mut current_field));
                    if current_row.iter().any(|f| !f.trim().is_empty()) {
                        rows.push(std::mem::take(&mut current_row));
                    } else {
                        current_row.clear();
                    }
                }
                _ => current_field.push(c),
            }
        }
    }

    if !current_field.is_empty() || !current_row.is_empty() {
        current_row.push(current_field);
        if current_row.iter().any(|f| !f.trim().is_empty()) {
            rows.push(current_row);
        }
    }

    rows
}
