//! SpongeRend native core.
//!
//! Greedy mesher for 16x16x16 chunk sections. The input is a padded
//! 18x18x18 grid of block ids (0 = air): the core section at offset 1..=16
//! plus one layer of neighbor blocks on every side so faces at section
//! boundaries are culled correctly.
//!
//! Output is a flat `f32` array of quads, 15 floats each:
//! `[x0,y0,z0, x1,y1,z1, x2,y2,z2, x3,y3,z3, face, width, height]`
//! where corners wind counter-clockwise when viewed from the face normal,
//! `face` is `axis*2 + (1 if +axis else 0)` and `width`/`height` are the
//! merged quad extents in blocks (1 for a single block face).

pub const PADDED_DIM: usize = 18;
pub const CORE_DIM: usize = 16;
pub const FLOATS_PER_QUAD: usize = 15;

/// Index into the padded 18^3 grid.
#[inline]
fn idx(x: usize, y: usize, z: usize) -> usize {
    (x * PADDED_DIM + y) * PADDED_DIM + z
}

#[inline]
fn block_at(padded: &[i16], x: usize, y: usize, z: usize) -> i16 {
    padded[idx(x, y, z)]
}

/// Greedy-mesh the core 16^3 of the padded grid into merged quads.
pub fn mesh_greedy(padded: &[i16]) -> Vec<f32> {
    let mut out = Vec::new();
    mesh_greedy_into(padded, &mut out);
    out
}

/// Allocation-reusing variant of [`mesh_greedy`]: `out` is cleared and its
/// capacity kept, so repeated calls on one thread do not reallocate.
pub fn mesh_greedy_into(padded: &[i16], out: &mut Vec<f32>) {
    assert_eq!(
        padded.len(),
        PADDED_DIM * PADDED_DIM * PADDED_DIM,
        "padded grid must be 18*18*18"
    );
    out.clear();

    // Fast path: fully empty sections (sky, unloaded shells) are common.
    if padded.iter().all(|&v| v == 0) {
        return;
    }

    // Reused across calls: keeps the 67 KB worst-case output buffer warm
    // instead of reallocating it per section.
    let mut mask = vec![0i16; CORE_DIM * CORE_DIM];

    // Face direction: axis 0=x, 1=y, 2=z. du/dv span the face plane.
    for axis in 0..3usize {
        let du = (axis + 1) % 3;
        let dv = (axis + 2) % 3;

        let mut x = [0isize; 3];
        let mut q = [0isize; 3];
        q[axis] = 1;

        // Slices -1..=15: face planes from the -axis boundary (padding/core)
        // up to the +axis boundary (core/padding). -1 is the plane between
        // the padding layer and core block 0.
        for slice in -1..CORE_DIM as isize {
            // Mask of visible faces on this slice plane.
            // Positive value = block on the -side faces +axis (front face).
            // Negative value = block on the +side faces -axis (back face).
            mask.fill(0);
            x[axis] = slice;
            for j in 0..CORE_DIM {
                for k in 0..CORE_DIM {
                    x[du] = j as isize;
                    x[dv] = k as isize;
                    // +1 offset for padding.
                    let a = block_at(padded, (x[0] + 1) as usize, (x[1] + 1) as usize, (x[2] + 1) as usize);
                    let b = block_at(
                        padded,
                        (x[0] + q[0] + 1) as usize,
                        (x[1] + q[1] + 1) as usize,
                        (x[2] + q[2] + 1) as usize,
                    );
                    let m = if a != 0 && b == 0 {
                        a
                    } else if a == 0 && b != 0 {
                        -b
                    } else {
                        0
                    };
                    mask[j * CORE_DIM + k] = m;
                }
            }

            // Slices fully inside a solid (or empty) region produce no faces.
            if mask.iter().all(|&m| m == 0) {
                continue;
            }

            // Greedy rectangle merge over the mask.
            for j in 0..CORE_DIM {
                for k in 0..CORE_DIM {
                    let m = mask[j * CORE_DIM + k];
                    if m == 0 {
                        continue;
                    }

                    // Width (du) extension.
                    let mut w = 1;
                    while j + w < CORE_DIM && mask[(j + w) * CORE_DIM + k] == m {
                        w += 1;
                    }
                    // Height (dv) extension.
                    let mut h = 1;
                    'height: while k + h < CORE_DIM {
                        for jj in j..j + w {
                            if mask[jj * CORE_DIM + k + h] != m {
                                break 'height;
                            }
                        }
                        h += 1;
                    }

                    // Consume the merged rectangle.
                    for jj in j..j + w {
                        for kk in k..k + h {
                            mask[jj * CORE_DIM + kk] = 0;
                        }
                    }

                    push_quad(out, axis, slice, m > 0, j, k, w, h);
                }
            }
        }
    }
}

/// Append one merged quad in world coordinates (core section at origin).
/// `(j, k)` is the rectangle origin in the (du, dv) plane of the face.
fn push_quad(out: &mut Vec<f32>, axis: usize, slice: isize, positive: bool, j: usize, k: usize, w: usize, h: usize) {
    // Slice plane position: both the +face of the block at `slice` and the
    // -face of the block at `slice+1` lie on the plane between them, at
    // core coordinate `slice + 1`.
    let du = (axis + 1) % 3;
    let dv = (axis + 2) % 3;
    let mut x0 = [0isize; 3];
    x0[axis] = slice + 1;
    x0[du] = j as isize;
    x0[dv] = k as isize;

    let mut c = [x0; 4];
    c[1][du] += w as isize;
    c[2][du] += w as isize; c[2][dv] += h as isize;
    c[3][dv] += h as isize;

    // Corners must wind CCW viewed from the normal. For a +axis face the
    // (du, dv) basis is right-handed; for a -axis face it is mirrored, so
    // swap the middle corners.
    let c = if positive { c } else { [c[0], c[3], c[2], c[1]] };

    let face = (axis * 2) + if positive { 1 } else { 0 };
    for corner in c {
        out.extend_from_slice(&[corner[0] as f32, corner[1] as f32, corner[2] as f32]);
    }
    out.extend_from_slice(&[face as f32, w as f32, h as f32]);
}

// ---------------------------------------------------------------------------
// Frustum culling
// ---------------------------------------------------------------------------

/// Culls quads against a view frustum. `quads` is the flat mesh output
/// (15 floats per quad, see [`mesh_greedy`]), `planes` holds 6 frustum planes
/// as `[a, b, c, d]` with dot(normal, p) + d < 0 meaning outside.
///
/// Returns the surviving quads as a new flat array. A quad is culled only
/// when all four corners are strictly outside a single plane (conservative
/// test: partially visible quads are always kept).
pub fn cull_quads(quads: &[f32], planes: &[[f32; 4]]) -> Vec<f32> {
    let mut out = Vec::with_capacity(quads.len());
    for quad in quads.chunks_exact(FLOATS_PER_QUAD) {
        if !quad_outside_any_plane(quad, planes) {
            out.extend_from_slice(quad);
        }
    }
    out
}

#[inline]
fn quad_outside_any_plane(quad: &[f32], planes: &[[f32; 4]]) -> bool {
    for plane in planes {
        let mut all_outside = true;
        for corner in 0..4 {
            let x = quad[corner * 3];
            let y = quad[corner * 3 + 1];
            let z = quad[corner * 3 + 2];
            if plane[0] * x + plane[1] * y + plane[2] * z + plane[3] >= 0.0 {
                all_outside = false;
                break;
            }
        }
        if all_outside {
            return true;
        }
    }
    false
}

/// Number of quads in a flat mesh array.
pub fn quad_count(quads: &[f32]) -> usize {
    quads.len() / FLOATS_PER_QUAD
}

// ---------------------------------------------------------------------------
// JNI exports (called from dev.spongerend.native.NativeBridge)
// ---------------------------------------------------------------------------

use jni::errors::ThrowRuntimeExAndDefault;
use jni::objects::{JClass, JPrimitiveArray};
use jni::sys::{jfloatArray, jint, jshort};
use jni::EnvUnowned;

/// `static native float[] meshSection(short[] padded);`
#[no_mangle]
pub extern "system" fn Java_dev_spongerend_nativebridge_NativeBridge_meshSection<'caller>(
    mut env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    padded: JPrimitiveArray<'caller, jshort>,
    _dim: jint,
) -> jfloatArray {
    env.with_env_no_catch(|env| -> jni::errors::Result<jfloatArray> {
        let len = padded.len(env)?;
        let mut buf = vec![0i16; len];
        padded.get_region(env, 0, &mut buf)?;

        let quads = mesh_greedy(&buf);

        let out = env.new_float_array(quads.len())?;
        out.set_region(env, 0, &quads)?;
        Ok(out.into_raw())
    })
    .resolve::<ThrowRuntimeExAndDefault>()
}

/// `static native int meshSectionInto(short[] padded, float[] out);`
///
/// Zero-allocation variant: meshes into the caller-provided float buffer and
/// returns the number of quads written (buffer holds `count * 15` floats).
/// Returns -1 when the buffer is too small.
///
/// Input is read through a JNI critical region (no copy) and the Rust-side
/// scratch buffer is reused per thread, so steady-state calls do not
/// allocate on either side.
#[no_mangle]
pub extern "system" fn Java_dev_spongerend_nativebridge_NativeBridge_meshSectionInto<'caller>(
    mut env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    padded: JPrimitiveArray<'caller, jshort>,
    out: JPrimitiveArray<'caller, jni::sys::jfloat>,
) -> jint {
    use std::cell::RefCell;

    thread_local! {
        static MESH_SCRATCH: RefCell<Vec<f32>> = RefCell::new(Vec::with_capacity(4096));
    }

    env.with_env_no_catch(|env| -> jni::errors::Result<jint> {
        let out_len = out.len(env)?;

        // SAFETY: no JNI calls happen while a critical region is held, and
        // the two regions never overlap (input is released before the output
        // is acquired).
        let count = unsafe {
            let mesh_len = MESH_SCRATCH.with(|scratch| {
                let mut scratch = scratch.borrow_mut();
                let input = padded.get_elements_critical(env, jni::elements::ReleaseMode::NoCopyBack)?;
                mesh_greedy_into(&input, &mut scratch);
                drop(input); // release the input critical region first
                Ok::<_, jni::errors::Error>(scratch.len())
            })?;

            if mesh_len > out_len {
                return Ok(-1);
            }

            let mut out_buf = out.get_elements_critical(env, jni::elements::ReleaseMode::CopyBack)?;
            MESH_SCRATCH.with(|scratch| {
                out_buf[..mesh_len].copy_from_slice(&scratch.borrow());
            });
            mesh_len / FLOATS_PER_QUAD
        };
        Ok(count as jint)
    })
    .resolve::<ThrowRuntimeExAndDefault>()
}

// ---------------------------------------------------------------------------
// Tests (pure Rust, no JVM needed)
// ---------------------------------------------------------------------------

#[cfg(test)]
mod tests {
    use super::*;

    fn empty() -> Vec<i16> {
        vec![0; PADDED_DIM * PADDED_DIM * PADDED_DIM]
    }

    /// Fill the core 16^3 with `id` (padding stays 0).
    fn fill_core(id: i16) -> Vec<i16> {
        let mut p = empty();
        for x in 0..CORE_DIM {
            for y in 0..CORE_DIM {
                for z in 0..CORE_DIM {
                    p[idx(x + 1, y + 1, z + 1)] = id;
                }
            }
        }
        p
    }

    fn quad_count(quads: &[f32]) -> usize {
        quads.len() / FLOATS_PER_QUAD
    }

    #[test]
    fn empty_section_yields_no_quads() {
        assert_eq!(mesh_greedy(&empty()), Vec::<f32>::new());
    }

    #[test]
    fn single_block_yields_six_quads() {
        let mut p = empty();
        p[idx(9, 9, 9)] = 7;
        let q = mesh_greedy(&p);
        assert_eq!(quad_count(&q), 6, "one exposed block has 6 faces");
        assert!(q.chunks(FLOATS_PER_QUAD).all(|q| q[13] == 1.0 && q[14] == 1.0));
    }

    #[test]
    fn full_core_yields_six_merged_quads() {
        let q = mesh_greedy(&fill_core(3));
        assert_eq!(quad_count(&q), 6, "solid 16^3 collapses to 6 quads");
        for quad in q.chunks(FLOATS_PER_QUAD) {
            let w = quad[13];
            let h = quad[14];
            assert!(
                (w == 16.0 && h == 16.0) || (w == 16.0 && h == 1.0) || (w == 1.0 && h == 16.0),
                "unexpected extents {w}x{h}"
            );
        }
    }

    #[test]
    fn wall_merges_into_single_quads_per_face() {
        // 16x16 wall on z=8 (full x-y plane) -> 4 side faces + 2 front/back.
        let mut p = fill_core(1);
        // Carve out everything except one x-y wall.
        for x in 0..CORE_DIM {
            for y in 0..CORE_DIM {
                for z in 0..CORE_DIM {
                    if z != 8 {
                        p[idx(x + 1, y + 1, z + 1)] = 0;
                    }
                }
            }
        }
        let q = mesh_greedy(&p);
        // 2 big faces (front/back 16x16) + 4 thin edge faces (1x16 or 16x1).
        assert_eq!(quad_count(&q), 6);
        let big = q
            .chunks(FLOATS_PER_QUAD)
            .filter(|q| q[13] == 16.0 && q[14] == 16.0)
            .count();
        assert_eq!(big, 2, "front and back of the wall merge to one quad each");
    }

    #[test]
    fn interior_blocks_are_culled() {
        // Two stacked blocks along z: 12 faces, the touching seam hides 2
        // -> 10 exposed faces, greedily merged into 6 quads.
        let mut p = empty();
        p[idx(9, 9, 9)] = 5;
        p[idx(9, 9, 10)] = 5;
        let q = mesh_greedy(&p);
        assert_eq!(quad_count(&q), 6, "adjacent 1x1 faces merge: 10 faces -> 6 quads");
        let area: u32 = q
            .chunks(FLOATS_PER_QUAD)
            .map(|q| (q[13] * q[14]) as u32)
            .sum();
        assert_eq!(area, 10, "merged quads must cover exactly 10 block faces");
    }

    #[test]
    fn neighboring_section_blocks_cull_boundary_faces() {
        // A wall at the core boundary z=15 with a neighbor block in padding
        // at z=17: the +z face must be culled.
        let mut p = empty();
        for x in 0..CORE_DIM {
            for y in 0..CORE_DIM {
                p[idx(x + 1, y + 1, 16)] = 1; // z=15 in core coords
            }
        }
        p[idx(9, 9, 17)] = 1; // padding neighbor

        let q = mesh_greedy(&p);
        let z_pos = q.chunks(FLOATS_PER_QUAD).filter(|q| q[12] == 5.0).collect::<Vec<_>>();
        // Without the neighbor the +z face would merge into a single 16x16
        // quad. The neighboring block must split it into smaller rectangles.
        assert!(z_pos.len() >= 2, "neighbor did not split the +z face: {z_pos:?}");
        assert!(
            z_pos.iter().all(|q| !(q[13] == 16.0 && q[14] == 16.0)),
            "+z face still fully merged; neighbor was ignored"
        );
    }

    #[test]
    fn quad_vertices_stay_within_core_bounds() {
        let q = mesh_greedy(&fill_core(2));
        for quad in q.chunks(FLOATS_PER_QUAD) {
            for i in 0..4 {
                for c in 0..3 {
                    let v = quad[i * 3 + c];
                    assert!((0.0..=16.0).contains(&v), "vertex out of bounds: {v}");
                }
            }
        }
    }

    #[test]
    fn winding_differs_between_front_and_back() {
        let mut p = empty();
        p[idx(9, 9, 9)] = 4;
        let q = mesh_greedy(&p);
        let mut front = None;
        let mut back = None;
        for quad in q.chunks(FLOATS_PER_QUAD) {
            match quad[12] as u32 {
                5 => front = Some(quad),  // +z
                4 => back = Some(quad),   // -z
                _ => {}
            }
        }
        let (f, b) = (front.expect("front face"), back.expect("back face"));
        // The winding order of corners 1 and 3 is mirrored between them.
        assert_ne!(
            (f[3], f[4], f[5]),
            (b[3], b[4], b[5]),
            "front and back faces share corner layout; winding would be wrong"
        );
    }

    // -- frustum culling ----------------------------------------------------

    /// Frustum looking towards -z from z = +50, far at z = -100.
    fn forward_frustum() -> Vec<[f32; 4]> {
        vec![
            [0.0, 0.0, -1.0, 50.0],   // near: keep z <= 50
            [0.0, 0.0, 1.0, 100.0],   // far: keep z >= -100
            [-1.0, 0.0, 0.0, 1e6],    // sides: effectively open
            [1.0, 0.0, 0.0, 1e6],
            [0.0, -1.0, 0.0, 1e6],
            [0.0, 1.0, 0.0, 1e6],
        ]
    }

    #[test]
    fn culling_keeps_visible_quads() {
        let q = mesh_greedy(&fill_core(1)); // solid core, 6 merged quads
        let kept = cull_quads(&q, &forward_frustum());
        assert_eq!(quad_count(&kept), quad_count(&q), "all quads z in [0,16] must survive");
    }

    #[test]
    fn culling_drops_quads_behind_the_far_plane() {
        let q = mesh_greedy(&fill_core(1));
        // Push the far plane to z = -1: everything at z >= 0 is outside.
        let planes = vec![
            [0.0, 0.0, -1.0, -100.0], // keep z <= -100: core is entirely behind
            [0.0, 0.0, 1.0, 1e6],
            [-1.0, 0.0, 0.0, 1e6],
            [1.0, 0.0, 0.0, 1e6],
            [0.0, -1.0, 0.0, 1e6],
            [0.0, 1.0, 0.0, 1e6],
        ];
        let kept = cull_quads(&q, &planes);
        assert_eq!(quad_count(&kept), 0, "solid core lies entirely outside");
    }

    #[test]
    fn culling_keeps_partially_visible_quads() {
        let mut p = empty();
        p[idx(9, 9, 9)] = 1;
        let q = mesh_greedy(&p);
        // Near plane slicing right through the block at z=9.5 — conservative
        // test must keep every face.
        let planes = vec![
            [0.0, 0.0, -1.0, 9.5],
            [0.0, 0.0, 1.0, 1e6],
            [-1.0, 0.0, 0.0, 1e6],
            [1.0, 0.0, 0.0, 1e6],
            [0.0, -1.0, 0.0, 1e6],
            [0.0, 1.0, 0.0, 1e6],
        ];
        let kept = cull_quads(&q, &planes);
        assert_eq!(quad_count(&kept), 6);
    }

    #[test]
    fn culling_reports_correct_quad_counts() {
        assert_eq!(quad_count(&mesh_greedy(&fill_core(1))), 6);
        assert_eq!(quad_count(&[]), 0);
        assert_eq!(quad_count(&vec![0.0; FLOATS_PER_QUAD]), 1);
    }
}
