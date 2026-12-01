//! Headless benchmark for the SpongeRend native core.
//!
//! Deterministic (fixed LCG seed), no dependencies: mesh throughput,
//! frustum-culling throughput and per-section cost breakdown.
//! Run: `cargo run --release --bin bench`

use spongerend_core::{cull_quads, mesh_greedy, quad_count, PADDED_DIM};

fn lcg(state: &mut u64) -> u64 {
    *state = state.wrapping_mul(6364136223846793005).wrapping_add(1442695040888963407);
    *state >> 33
}

fn gen_section(seed: u64, fill: f64) -> Vec<i16> {
    let mut state = seed.wrapping_mul(0x9E3779B97F4A7C15);
    let mut p = vec![0i16; PADDED_DIM * PADDED_DIM * PADDED_DIM];
    for x in 1..17usize {
        for y in 1..17usize {
            for z in 1..17usize {
                if (lcg(&mut state) as f64 / (u64::MAX as f64)) < fill {
                    p[(x * PADDED_DIM + y) * PADDED_DIM + z] = (lcg(&mut state) % 64 + 1) as i16;
                }
            }
        }
    }
    p
}

fn frustum() -> Vec<[f32; 4]> {
    vec![
        [0.0, 0.0, -1.0, 50.0],
        [0.0, 0.0, 1.0, 200.0],
        [-1.0, 0.0, -0.5, 100.0],
        [1.0, 0.0, -0.5, 100.0],
        [0.0, -1.0, -0.5, 100.0],
        [0.0, 1.0, -0.5, 100.0],
    ]
}

fn main() {
    let n = 4000;
    let sections: Vec<Vec<i16>> = (0..n)
        .map(|i| gen_section(i as u64, if i % 3 == 0 { 0.35 } else if i % 3 == 1 { 0.65 } else { 1.0 }))
        .collect();

    // Warm-up + timing: mesh
    let t0 = std::time::Instant::now();
    let mut total_quads = 0usize;
    for s in &sections {
        let quads = mesh_greedy(s);
        total_quads += quad_count(&quads);
    }
    let mesh_time = t0.elapsed();
    let mesh_per = mesh_time.as_secs_f64() * 1e3 / n as f64;

    // Timing: cull (re-mesh is excluded; cull on stored meshes)
    let meshes: Vec<Vec<f32>> = sections.iter().map(|s| mesh_greedy(s)).collect();
    let planes = frustum();
    let t0 = std::time::Instant::now();
    let mut kept_quads = 0usize;
    for m in &meshes {
        kept_quads += quad_count(&cull_quads(m, &planes));
    }
    let cull_time = t0.elapsed();
    let cull_per = cull_time.as_secs_f64() * 1e3 / n as f64;

    println!("SpongeRend native core benchmark ({n} sections, deterministic)");
    println!("  mesh_greedy : {mesh_per:.4} ms/section | {:.0} sections/s | {total_quads} quads total ({:.1} quads/section)",
        n as f64 / mesh_time.as_secs_f64(), total_quads as f64 / n as f64);
    println!("  cull_quads  : {cull_per:.4} ms/section | {:.0} sections/s | {kept_quads} quads kept (culled {:.1}%)",
        n as f64 / cull_time.as_secs_f64(),
        100.0 - 100.0 * kept_quads as f64 / total_quads as f64);
    println!("  budget check: 20 ticks/s * 24 rebuilds = 480 sections/s -> mesh headroom {:.0}x",
        (n as f64 / mesh_time.as_secs_f64()) / 480.0);
}
